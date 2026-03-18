package org.dw.cache.autoconfigure.support;

import java.io.IOException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.api.exception.CacheSerializationException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.port.CacheCodec;

/**
 * 基于 Jackson 的缓存编解码器。
 * <p>
 * 除了序列化值本身，还会把逻辑过期窗口、刷新冷却和最后刷新时间一并编码进去，
 * 这样远程层也能完整保留逻辑过期语义。
 */
public class JacksonCacheCodec implements CacheCodec {

    private final ObjectMapper objectMapper;

    public JacksonCacheCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public byte[] encode(CacheEntry entry) {
        try {
            SerializedCacheEntry payload = new SerializedCacheEntry();
            // value 先转成 JsonNode，再统一写 JSON，目的是让 nullValue / 逻辑过期元数据一起入库。
            payload.setValue(entry.getValue() == null ? null : objectMapper.valueToTree(entry.getValue()));
            payload.setNullValue(entry.isNullValue());
            payload.setLogicalExpireAtMillis(entry.getLogicalExpireAtMillis());
            payload.setRefreshCooldownMillis(entry.getRefreshCooldownMillis());
            payload.setLastRefreshAtMillis(entry.getLastRefreshAtMillis());
            return objectMapper.writeValueAsBytes(payload);
        } catch (IOException ioException) {
            throw new CacheSerializationException("缓存编码失败", ioException, java.util.Map.of());
        }
    }

    @Override
    public CacheEntry decode(byte[] bytes, Class<?> valueType) {
        try {
            SerializedCacheEntry payload = objectMapper.readValue(bytes, SerializedCacheEntry.class);
            if (payload.isNullValue()) {
                return rebuild(CacheEntry.nullValue(), payload);
            }
            Class<?> targetType = valueType == null ? Object.class : valueType;
            Object value = payload.getValue() == null
                    ? null
                    : objectMapper.convertValue(payload.getValue(), objectMapper.constructType(targetType));
            return rebuild(value == null ? CacheEntry.nullValue() : CacheEntry.of(value), payload);
        } catch (IOException ioException) {
            throw new CacheSerializationException("缓存解码失败", ioException, java.util.Map.of("valueType", valueType == null ? "Object" : valueType.getName()));
        }
    }

    private CacheEntry rebuild(CacheEntry base, SerializedCacheEntry payload) {
        if (payload.getLogicalExpireAtMillis() == null) {
            return base;
        }
        // 逻辑过期相关元数据只有在样本里存在时才重建，普通条目保持最轻量表示。
        return base.withLogicalWindow(payload.getLogicalExpireAtMillis(),
                payload.getRefreshCooldownMillis() == null ? 0L : payload.getRefreshCooldownMillis(),
                payload.getLastRefreshAtMillis() == null ? 0L : payload.getLastRefreshAtMillis());
    }

    /**
     * 缓存序列化载体。
     */
    public static class SerializedCacheEntry {
        private JsonNode value;
        private boolean nullValue;
        private Long logicalExpireAtMillis;
        private Long refreshCooldownMillis;
        private Long lastRefreshAtMillis;

        public JsonNode getValue() {
            return value;
        }

        public void setValue(JsonNode value) {
            this.value = value;
        }

        public boolean isNullValue() {
            return nullValue;
        }

        public void setNullValue(boolean nullValue) {
            this.nullValue = nullValue;
        }

        public Long getLogicalExpireAtMillis() {
            return logicalExpireAtMillis;
        }

        public void setLogicalExpireAtMillis(Long logicalExpireAtMillis) {
            this.logicalExpireAtMillis = logicalExpireAtMillis;
        }

        public Long getRefreshCooldownMillis() {
            return refreshCooldownMillis;
        }

        public void setRefreshCooldownMillis(Long refreshCooldownMillis) {
            this.refreshCooldownMillis = refreshCooldownMillis;
        }

        public Long getLastRefreshAtMillis() {
            return lastRefreshAtMillis;
        }

        public void setLastRefreshAtMillis(Long lastRefreshAtMillis) {
            this.lastRefreshAtMillis = lastRefreshAtMillis;
        }
    }
}
