package com.valcub.modules.dictionary.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.valcub.shared.port.DictionaryOptionsQuery.Option;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class DictionarySnapshotCache {
    private static final Logger log = LoggerFactory.getLogger(DictionarySnapshotCache.class);
    private static final Duration TTL = Duration.ofMinutes(30);
    private static final String PREFIX = "vaxt:dictionary-options:v1:";

    private final RedissonClient redis;
    private final ObjectMapper json;
    private final ObjectReader reader;

    public DictionarySnapshotCache(ObjectProvider<RedissonClient> clients, ObjectMapper json) {
        this.redis = clients.getIfAvailable();
        this.json = json;
        this.reader = json.readerFor(new TypeReference<Map<String, List<Option>>>() {})
                .with(DeserializationFeature.USE_LONG_FOR_INTS, DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                        DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
    }

    public Map<String, List<Option>> get(String version) {
        if (redis == null) return null;
        try {
            String payload = bucket(version).get();
            return payload == null ? null : reader.readValue(payload);
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot read dictionary snapshot from Redis", ex);
            return null;
        }
    }

    public void put(String version, Map<String, List<Option>> options) {
        if (redis == null) return;
        try {
            bucket(version).set(json.writeValueAsString(options), TTL);
        } catch (RedisException | JsonProcessingException ex) {
            log.warn("Cannot store dictionary snapshot in Redis", ex);
        }
    }

    private RBucket<String> bucket(String version) {
        return redis.getBucket(PREFIX + version, StringCodec.INSTANCE);
    }
}
