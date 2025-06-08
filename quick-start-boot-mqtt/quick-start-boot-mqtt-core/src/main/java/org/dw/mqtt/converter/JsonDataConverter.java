package org.dw.mqtt.converter;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JSON 数据转换器
 */
public class JsonDataConverter implements DataConverter {
    private static final Logger logger = LoggerFactory.getLogger(JsonDataConverter.class);
    private final ObjectMapper objectMapper;

    public JsonDataConverter() {
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public byte[] toBytes(Object obj) {
        try {
            return objectMapper.writeValueAsBytes(obj);
        } catch (Exception e) {
            logger.error("Convert object to bytes failed", e);
            throw new RuntimeException("Convert object to bytes failed", e);
        }
    }

    @Override
    public <T> T fromBytes(byte[] bytes, Class<T> clazz) {
        try {
            return objectMapper.readValue(bytes, clazz);
        } catch (Exception e) {
            logger.error("Convert bytes to object failed", e);
            throw new RuntimeException("Convert bytes to object failed", e);
        }
    }
} 