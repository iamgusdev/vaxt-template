package com.valcub.integrations.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Two-tier (L1 monotonic-revision heap + L2 Redis) cache for {@code (revision, userId) -> (permission -> orgIds)}. */
@Component
public class PermissionDataScopeCache {
    private static final Logger log = LoggerFactory.getLogger(PermissionDataScopeCache.class);
    static final Duration TTL = Duration.ofMinutes(30);
    static final String PREFIX = "vaxt:perm-org-scope:v1:";
    private static final int MAX_L1_USERS = 4096;

    interface StringBucketStore {
        String get(String key);
        void set(String key, String value, Duration ttl);
    }

    private record L1Bucket(long revision, ConcurrentHashMap<String, Map<String, Set<String>>> byUser) {}

    private final StringBucketStore store;
    private final ObjectMapper json;
    private final ObjectReader reader;
    private final AtomicReference<L1Bucket> l1 = new AtomicReference<>(new L1Bucket(Long.MIN_VALUE, new ConcurrentHashMap<>()));

    @Autowired
    public PermissionDataScopeCache(ObjectProvider<RedissonClient> clients, ObjectMapper json) {
        this(clients.getIfAvailable() instanceof RedissonClient r ? new StringBucketStore() {
            @Override public String get(String k) { return r.<String>getBucket(k, StringCodec.INSTANCE).get(); }
            @Override public void set(String k, String v, Duration t) { r.<String>getBucket(k, StringCodec.INSTANCE).set(v, t); }
        } : null, json);
    }

    PermissionDataScopeCache(StringBucketStore store, ObjectMapper json) {
        this.store = store;
        this.json = json;
        this.reader = json.readerFor(new TypeReference<HashMap<String, Set<String>>>() {});
    }

    public Map<String, Set<String>> get(long revision, String userId) {
        if (store == null) return null;
        L1Bucket b = l1.get();
        if (b.revision == revision) {
            Map<String, Set<String>> hit = b.byUser.get(userId);
            if (hit != null) return hit;
        }
        try {
            String payload = store.get(cacheKey(revision, userId));
            if (payload == null) return null;
            Map<String, Set<String>> frozen = freeze(reader.readValue(payload));
            putL1(revision, userId, frozen);
            return frozen;
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot read permission org-scope from Redis for user {}", userId, ex);
            return null;
        }
    }

    public void put(long revision, String userId, Map<String, Set<String>> scopes) {
        if (store == null) return;
        Map<String, Set<String>> frozen = freeze(scopes);
        putL1(revision, userId, frozen);
        try {
            store.set(cacheKey(revision, userId), json.writeValueAsString(frozen), TTL);
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot store permission org-scope in Redis for user {}", userId, ex);
        }
    }

    private void putL1(long revision, String userId, Map<String, Set<String>> scopes) {
        L1Bucket cur = l1.updateAndGet(b -> revision > b.revision ? new L1Bucket(revision, new ConcurrentHashMap<>()) : b);
        if (cur.revision == revision && cur.byUser.size() < MAX_L1_USERS) cur.byUser.put(userId, scopes);
    }

    private static Map<String, Set<String>> freeze(Map<String, Set<String>> raw) {
        if (raw == null || raw.isEmpty()) return Map.of();
        Map<String, Set<String>> copy = HashMap.newHashMap(raw.size());
        raw.forEach((k, v) -> copy.put(k, v == null || v.isEmpty() ? Set.of() : Set.copyOf(v)));
        return Map.copyOf(copy);
    }

    static String cacheKey(long revision, String userId) {
        return PREFIX + revision + ":" + userId;
    }
}
