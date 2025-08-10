package org.dw.cache.spi.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.spi.CacheSerializer;

/**
 * 基于 Jackson 的默认序列化器。
 */
public class JacksonCacheSerializer implements CacheSerializer {

    private final ObjectMapper objectMapper;

    public JacksonCacheSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public <T> byte[] serialize(T value) {
        try {
            return objectMapper.writeValueAsBytes(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Serialize cache value failed", e);
        }
    }

    @Override
    public <T> T deserialize(byte[] bytes, Class<T> type) {
        try {
            return objectMapper.readValue(bytes, type);
        } catch (Exception e) {
            throw new IllegalStateException("Deserialize cache value failed", e);
        }
    }
}

