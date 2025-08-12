package org.dw.cache.spi;

import java.util.Map;
import java.util.Objects;


public record CacheKey(
        String namespace,
        String entity,
        String id,
        String version,
        Map<String, Object> attrs
) {
    public CacheKey {
        // 可以添加参数校验
        Objects.requireNonNull(namespace, "namespace cannot be null");
        Objects.requireNonNull(entity, "entity cannot be null");
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(version, "version cannot be null");
        if (attrs == null) {
            attrs = Map.of();
        } else {
            // 创建不可变副本
            attrs = Map.copyOf(attrs);
        }
    }
}