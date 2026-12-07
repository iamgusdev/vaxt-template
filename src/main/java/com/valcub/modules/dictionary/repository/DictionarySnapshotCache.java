package com.valcub.modules.dictionary.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.valcub.shared.port.DictionaryOptionsQuery.Option;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Two-tier (L1 version-checked heap + L2 Redis) cache for dictionary options snapshots. */
@Component
public class DictionarySnapshotCache {
    private static final Logger log = LoggerFactory.getLogger(DictionarySnapshotCache.class);
    private static final Duration TTL = Duration.ofMinutes(30);
    private static final String PREFIX = "vaxt:dictionary-options:v1:";

    private record L1Snapshot(String version, Map<String, List<Option>> options) {}

    private final RedissonClient redis;
    private final ObjectMapper json;
    private final ObjectReader reader;
    private volatile L1Snapshot l1;

    @Autowired
    public DictionarySnapshotCache(ObjectProvider<RedissonClient> clients, ObjectMapper json) {
        this.redis = clients.getIfAvailable();
        this.json = json;
        this.reader = json.readerFor(new TypeReference<Map<String, List<Option>>>() {})
                .with(DeserializationFeature.USE_LONG_FOR_INTS, DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                        DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
    }

    public Map<String, List<Option>> get(String version) {
        if (redis == null) return null;
        L1Snapshot hit = l1;
        if (hit != null && hit.version.equals(version)) return hit.options;
        try {
            String payload = redis.<String>getBucket(PREFIX + version, StringCodec.INSTANCE).get();
            if (payload == null) return null;
            Map<String, List<Option>> frozen = freeze(reader.readValue(payload));
            l1 = new L1Snapshot(version, frozen);
            return frozen;
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot read dictionary snapshot from Redis", ex);
            return null;
        }
    }

    public void put(String version, Map<String, List<Option>> options) {
        if (redis == null) return;
        Map<String, List<Option>> frozen = freeze(options);
        l1 = new L1Snapshot(version, frozen);
        try {
            redis.<String>getBucket(PREFIX + version, StringCodec.INSTANCE).set(json.writeValueAsString(frozen), TTL);
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot store dictionary snapshot in Redis", ex);
        }
    }

    private static Map<String, List<Option>> freeze(Map<String, List<Option>> raw) {
        if (raw == null || raw.isEmpty()) return Map.of();
        Map<String, List<Option>> copy = new LinkedHashMap<>(raw.size());
        raw.forEach((k, v) -> copy.put(k, v == null || v.isEmpty() ? List.of() : List.copyOf(v)));
        return Map.copyOf(copy);
    }
}
