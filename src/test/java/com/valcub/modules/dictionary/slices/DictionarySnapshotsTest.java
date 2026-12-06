package com.valcub.modules.dictionary.slices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.modules.dictionary.repository.DictionaryMapper;
import com.valcub.modules.dictionary.repository.DictionarySnapshotCache;
import com.valcub.modules.dictionary.repository.DictionarySnapshots;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
class DictionarySnapshotsTest {
    @Autowired DictionaryMapper mapper;
    @Autowired PlatformTransactionManager tx;
    @Autowired ObjectMapper json;
    @Autowired TokenProvider tokens;
    @Autowired MockMvc mvc;

    private final Map<String, String> redisValues = new ConcurrentHashMap<>();
    private Consumer<String> beforePut = key -> {};
    private boolean redisDown;
    private DictionaryMapper reads;
    private DictionarySnapshots snapshots;
    private String bearer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void connectCacheDoubleToDatabase() {
        var redis = mock(RedissonClient.class);
        when(redis.<String>getBucket(anyString(), eq(StringCodec.INSTANCE))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            RBucket<String> bucket = mock(RBucket.class);
            when(bucket.get()).thenAnswer(ignored -> {
                if (redisDown) throw new RedisException("offline");
                return redisValues.get(key);
            });
            doAnswer(call -> {
                if (redisDown) throw new RedisException("offline");
                beforePut.accept(key);
                Duration ttl = call.getArgument(1);
                assertThat(ttl).isPositive();
                redisValues.put(key, call.getArgument(0));
                return null;
            }).when(bucket).set(anyString(), any(Duration.class));
            return bucket;
        });
        ObjectProvider<RedissonClient> clients = mock(ObjectProvider.class);
        when(clients.getIfAvailable()).thenReturn(redis);
        reads = mock(DictionaryMapper.class, delegatesTo(mapper));
        snapshots = new DictionarySnapshots(reads, new DictionarySnapshotCache(clients, json), tx);
        bearer = "Bearer " + tokens.createToken(new CurrentUser("1", "admin",
                Set.of("dictionaries:create", "dictionaries:update", "dictionaries:delete"), Map.of()));
    }

    @Test
    void eachMutationInvalidatesAllOptionsAndWarmReadsOnlyFetchTheVersion() throws Exception {
        String code = "cache.lifecycle";
        var path = "/dictionaries/" + code;
        snapshots.allOptions();
        assertThat(snapshots.allOptions().get("sys.enabled").getFirst().value()).isEqualTo(true);
        verify(reads, times(1)).snapshotRows();
        create(code);
        assertThat(snapshots.allOptions()).containsKey(code);
        assertThat(snapshots.allOptions().get(code)).isEmpty();
        mutate(post(path + "/items"), Map.of("value", 0, "label", "零"));
        assertThat(snapshots.allOptions().get(code).getFirst().value()).isEqualTo(0L);
        var row = mapper.listItems(Set.of(code)).getFirst();
        mutate(put(path + "/items/" + row.id()), Map.of("label", "未填", "sortOrder", 1,
                "enabled", true, "revision", row.revision()));
        assertThat(snapshots.allOptions().get(code).getFirst().label()).isEqualTo("未填");
        mutate(put(path), Map.of("name", "已停用", "enabled", false, "revision", mapper.getType(code).revision()));
        assertThat(snapshots.allOptions().get(code).getFirst().enabled()).isFalse();
        mutate(delete(path).param("revision", Long.toString(mapper.getType(code).revision())), null);
        assertThat(snapshots.allOptions()).doesNotContainKey(code);
        verify(reads, times(6)).snapshotRows();
    }

    @Test
    void rolledBackWritesNeverPublishUncommittedTypesOrGenerations() {
        String code = "cache.tx";
        String committed = mapper.catalogVersion();
        new TransactionTemplate(tx).executeWithoutResult(status -> {
            create(code);
            assertThat(mapper.catalogVersion()).isNotEqualTo(committed);
            assertThat(snapshots.allOptions()).doesNotContainKey(code);
            status.setRollbackOnly();
        });
        assertThat(mapper.catalogVersion()).isEqualTo(committed);
        assertThat(snapshots.allOptions()).doesNotContainKey(code);
        verify(reads).snapshotRows();
    }

    @Test
    void oldFillFinishingAfterANewCommitCannotReplaceTheNewSnapshot() throws Exception {
        String code = "cache.slow";
        String oldVersion = mapper.catalogVersion();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        beforePut = key -> {
            if (key.endsWith(oldVersion)) {
                started.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Slow fill did not resume");
                } catch (InterruptedException ex) {
                    throw new AssertionError(ex);
                }
            }
        };
        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = executor.submit(snapshots::allOptions);
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                create(code);
                assertThat(snapshots.allOptions()).containsKey(code);
            } finally {
                release.countDown();
            }
            assertThat(first.get(5, TimeUnit.SECONDS)).doesNotContainKey(code);
        }
        assertThat(snapshots.allOptions()).containsKey(code);
        verify(reads, times(2)).snapshotRows();
    }

    @Test
    void brokenCacheFallsBackToCommittedDatabaseData() {
        var expected = snapshots.allOptions();
        redisValues.replaceAll((key, value) -> "{broken");
        assertThat(snapshots.allOptions()).isEqualTo(expected);
        redisDown = true;
        assertThat(snapshots.allOptions()).isEqualTo(expected);
        verify(reads, times(3)).snapshotRows();
    }

    private void create(String code) {
        mutate(post("/dictionaries"), Map.of("code", code, "name", code, "valueType", "integer"));
    }

    private void mutate(MockHttpServletRequestBuilder request, Object body) {
        try {
            request.header("Authorization", bearer);
            if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
            var result = mvc.perform(request).andReturn().getResponse();
            JsonNode response = json.readTree(result.getContentAsByteArray());
            assertThat(response.path("success").asBoolean()).as(response.toString()).isTrue();
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }
}
