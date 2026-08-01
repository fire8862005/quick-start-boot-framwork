package org.dw.cache.autoconfigure.support;

import java.io.IOException;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.api.exception.CacheSerializationException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheCodec;

/**
 * 基于 Jackson 的缓存编解码器。
 * <p>
 * 编码载体包含明确格式版本，解码时使用完整泛型类型，不启用默认多态类型信息。
 */
public class JacksonCacheCodec implements CacheCodec {

    private static final int CURRENT_FORMAT_VERSION = 1;

    private final ObjectMapper objectMapper;

    public JacksonCacheCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public byte[] encode(CacheEntry entry) {
        try {
            SerializedCacheEntry payload = new SerializedCacheEntry();
            payload.setFormatVersion(CURRENT_FORMAT_VERSION);
            payload.setValue(entry.getValue() == null ? null : objectMapper.valueToTree(entry.getValue()));
            payload.setNullValue(entry.isNullValue());
            payload.setCreatedAtMillis(entry.getCreatedAtMillis());
            payload.setLogicalExpireAtMillis(entry.getLogicalExpireAtMillis());
            return objectMapper.writeValueAsBytes(payload);
        }
        catch (IOException | IllegalArgumentException exception) {
            throw new CacheSerializationException("缓存编码失败", exception, Map.of());
        }
    }

    @Override
    public CacheEntry decode(byte[] bytes, CacheValueType<?> valueType) {
        try {
            SerializedCacheEntry payload = objectMapper.readValue(bytes, SerializedCacheEntry.class);
            if (payload.getFormatVersion() != CURRENT_FORMAT_VERSION) {
                throw new CacheSerializationException("不支持的缓存数据格式版本", null,
                        Map.of("formatVersion", payload.getFormatVersion()));
            }
            CacheEntry base;
            if (payload.isNullValue()) {
                base = CacheEntry.nullValue(payload.getCreatedAtMillis());
            }
            else {
                Object value = payload.getValue() == null ? null
                        : objectMapper.convertValue(payload.getValue(), objectMapper.constructType(valueType.type()));
                base = value == null ? CacheEntry.nullValue(payload.getCreatedAtMillis())
                        : CacheEntry.of(value, payload.getCreatedAtMillis());
            }
            return payload.getLogicalExpireAtMillis() == null ? base
                    : base.withLogicalExpiry(payload.getLogicalExpireAtMillis());
        }
        catch (CacheSerializationException exception) {
            throw exception;
        }
        catch (IOException | IllegalArgumentException exception) {
            throw new CacheSerializationException("缓存解码失败", exception,
                    Map.of("valueType", valueType.type().getTypeName()));
        }
    }

    /**
     * 缓存序列化载体。
     */
    public static class SerializedCacheEntry {

        private int formatVersion;

        private JsonNode value;

        private boolean nullValue;

        private long createdAtMillis;

        private Long logicalExpireAtMillis;

        public int getFormatVersion() {
            return formatVersion;
        }

        public void setFormatVersion(int formatVersion) {
            this.formatVersion = formatVersion;
        }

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

        public long getCreatedAtMillis() {
            return createdAtMillis;
        }

        public void setCreatedAtMillis(long createdAtMillis) {
            this.createdAtMillis = createdAtMillis;
        }

        public Long getLogicalExpireAtMillis() {
            return logicalExpireAtMillis;
        }

        public void setLogicalExpireAtMillis(Long logicalExpireAtMillis) {
            this.logicalExpireAtMillis = logicalExpireAtMillis;
        }

    }

}
