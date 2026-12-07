package com.valcub.integrations.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.integrations.persistence.PermissionDataScopeCache.StringBucketStore;
import com.valcub.integrations.persistence.SystemDirectoryMapper.PermissionOrgScopeRow;
import com.valcub.vaxt.model.CurrentUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.redisson.client.RedisException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionDataScopeCacheTest {

    private final ObjectMapper json = new ObjectMapper();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cachesPermissionToOrgIdsInL1AndL2AndInvalidatesOnRevisionBump() {
        Map<String, String> redisData = new HashMap<>();
        AtomicReference<Duration> lastTtl = new AtomicReference<>();
        AtomicInteger l2Reads = new AtomicInteger();
        PermissionDataScopeCache cache = new PermissionDataScopeCache(new StringBucketStore() {
            @Override public String get(String key) { l2Reads.incrementAndGet(); return redisData.get(key); }
            @Override public void set(String key, String value, Duration ttl) { redisData.put(key, value); lastTtl.set(ttl); }
        }, json);

        AtomicLong revision = new AtomicLong(7L);
        AtomicInteger dbCalls = new AtomicInteger();
        AtomicReference<List<PermissionOrgScopeRow>> rowsRef = new AtomicReference<>(List.of(
                new PermissionOrgScopeRow("users:query", "org-sh"),
                new PermissionOrgScopeRow("users:query", "org-bj"),
                new PermissionOrgScopeRow("users:query", "org-bj"),
                new PermissionOrgScopeRow("users:create", "org-sz"),
                new PermissionOrgScopeRow("roles:query", null)
        ));

        MyBatisSystemDirectoryAdapter adapter = new MyBatisSystemDirectoryAdapter(
                stubMapper(revision, dbCalls, rowsRef),
                cache
        );
        authenticate("u-1");

        // First call populates L1 + L2
        Map<String, Set<String>> first = adapter.resolveAllOrgIds();
        assertEquals(1, dbCalls.get());
        assertEquals(PermissionDataScopeCache.TTL, lastTtl.get());
        assertEquals(Set.of("org-sh", "org-bj"), first.get("users:query"));
        assertEquals(Set.of("org-sz"), first.get("users:create"));
        assertEquals(Set.of(), first.get("roles:query"));

        // Subsequent calls hit L1 directly with 0 DB and 0 L2 reads
        int readsAfterWarmup = l2Reads.get();
        assertEquals(Set.of("org-sh", "org-bj"), adapter.resolveOrgIds("users:query"));
        assertEquals(Set.of("org-sz"), adapter.resolveOrgIds("users:create"));
        assertEquals(Set.of(), adapter.resolveOrgIds("unknown:perm"));
        assertEquals(1, dbCalls.get());
        assertEquals(readsAfterWarmup, l2Reads.get());

        // Bumping revision invalidates both L1 and L2 immediately
        revision.set(8L);
        rowsRef.set(List.of(new PermissionOrgScopeRow("users:query", "org-sh")));
        assertEquals(Set.of("org-sh"), adapter.resolveOrgIds("users:query"));
        assertEquals(2, dbCalls.get());
        assertTrue(redisData.containsKey(PermissionDataScopeCache.cacheKey(8L, "u-1")));
    }

    @Test
    void cachesEmptyResultAndFallsBackCleanlyWhenRedisThrows() {
        Map<String, String> redisData = new HashMap<>();
        PermissionDataScopeCache cache = new PermissionDataScopeCache(new StringBucketStore() {
            @Override public String get(String key) { return redisData.get(key); }
            @Override public void set(String key, String value, Duration ttl) { redisData.put(key, value); }
        }, json);

        AtomicLong revision = new AtomicLong(1L);
        AtomicInteger dbCalls = new AtomicInteger();
        AtomicReference<List<PermissionOrgScopeRow>> rowsRef = new AtomicReference<>(List.of());

        MyBatisSystemDirectoryAdapter adapter = new MyBatisSystemDirectoryAdapter(
                stubMapper(revision, dbCalls, rowsRef),
                cache
        );
        authenticate("u-empty");

        assertTrue(adapter.resolveAllOrgIds().isEmpty());
        assertTrue(adapter.resolveAllOrgIds().isEmpty());
        assertEquals(1, dbCalls.get());

        // Redis failure falls back to DB without throwing
        PermissionDataScopeCache failingCache = new PermissionDataScopeCache(new StringBucketStore() {
            @Override public String get(String key) { throw new RedisException("redis read down"); }
            @Override public void set(String key, String value, Duration ttl) { throw new RedisException("redis write down"); }
        }, json);
        rowsRef.set(List.of(new PermissionOrgScopeRow("users:query", "org-sh")));
        MyBatisSystemDirectoryAdapter fallbackAdapter = new MyBatisSystemDirectoryAdapter(
                stubMapper(revision, dbCalls, rowsRef),
                failingCache
        );
        assertEquals(Set.of("org-sh"), fallbackAdapter.resolveOrgIds("users:query"));
    }

    @Test
    void propertyCacheKeysAreInjectiveAndL1NeverRegressesOrMutates() {
        Map<String, String> l2 = new HashMap<>();
        AtomicInteger l2Reads = new AtomicInteger();
        PermissionDataScopeCache cache = new PermissionDataScopeCache(new StringBucketStore() {
            @Override public String get(String key) { l2Reads.incrementAndGet(); return l2.get(key); }
            @Override public void set(String key, String value, Duration ttl) { l2.put(key, value); }
        }, json);

        Random rng = new Random(0x9E3779B9L);
        String[] userParts = {"u1", "1:2", "a:b:c", "", "admin"};
        for (int i = 0; i < 400; i++) {
            long r1 = rng.nextInt(100);
            long r2 = rng.nextInt(100);
            String u1 = userParts[rng.nextInt(userParts.length)] + rng.nextInt(5);
            String u2 = userParts[rng.nextInt(userParts.length)] + rng.nextInt(5);
            if (r1 != r2 || !u1.equals(u2)) {
                assertNotEquals(PermissionDataScopeCache.cacheKey(r1, u1), PermissionDataScopeCache.cacheKey(r2, u2));
            }
        }

        long maxRev = 0L;
        for (int step = 1; step <= 200; step++) {
            maxRev += rng.nextInt(3) + 1;
            String user = "u-" + rng.nextInt(8);
            String permKey = "mod:act:" + step;
            Map<String, Set<String>> fresh = Map.of(permKey, Set.of("org-" + maxRev));
            cache.put(maxRev, user, fresh);

            // Stale thread writing older revision must never overwrite L1
            cache.put(Math.max(0L, maxRev - 1), user, Map.of(permKey, Set.of("org-stale")));

            int beforeReads = l2Reads.get();
            Map<String, Set<String>> hit = cache.get(maxRev, user);
            assertEquals(fresh, hit);
            assertEquals(beforeReads, l2Reads.get());
            assertThrows(UnsupportedOperationException.class, () -> hit.put("evil:perm", Set.of("x")));
            assertThrows(UnsupportedOperationException.class, () -> hit.get(permKey).add("x"));
        }
    }

    @Test
    void propertyConcurrentRevisionRaceAlwaysConvergesToMaxRevisionInL1() throws Exception {
        Map<String, String> l2 = new ConcurrentHashMap<>();
        AtomicInteger l2Reads = new AtomicInteger();
        PermissionDataScopeCache cache = new PermissionDataScopeCache(new StringBucketStore() {
            @Override public String get(String key) { l2Reads.incrementAndGet(); return l2.get(key); }
            @Override public void set(String key, String value, Duration ttl) { l2.put(key, value); }
        }, json);

        int threads = 8;
        long maxRev = 500L;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            final int tid = t;
            pool.submit(() -> {
                try {
                    start.await();
                    for (long rev = tid + 1; rev <= maxRev; rev += threads) {
                        cache.put(rev, "u-race", Map.of("orders:query", Set.of("org-" + rev)));
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdownNow();

        int readsBefore = l2Reads.get();
        Map<String, Set<String>> latest = cache.get(maxRev, "u-race");
        assertEquals(Map.of("orders:query", Set.of("org-" + maxRev)), latest);
        assertEquals(readsBefore, l2Reads.get(), "Highest revision must be present in L1 after concurrent race");
    }

    private static void authenticate(String userId) {
        CurrentUser principal = new CurrentUser(userId, "user_" + userId, Set.of(), Map.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private static SystemDirectoryMapper stubMapper(
            AtomicLong revision,
            AtomicInteger dbCalls,
            AtomicReference<List<PermissionOrgScopeRow>> rowsRef
    ) {
        return (SystemDirectoryMapper) Proxy.newProxyInstance(
                SystemDirectoryMapper.class.getClassLoader(),
                new Class<?>[]{SystemDirectoryMapper.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "selectCurrentRevision" -> revision.get();
                    case "selectAllPermissionOrgScopeRows" -> {
                        dbCalls.incrementAndGet();
                        yield rowsRef.get();
                    }
                    default -> throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );
    }
}
