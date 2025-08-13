package org.dw.cache.spi.impl;

import java.util.Map;

import org.dw.cache.spi.CacheKey;
import org.dw.cache.spi.CacheKeyGenerator;

import quick.start.boot.core.utils.StableHashUtils;

/**
 * 默认 Key 生成器。
 * 格式：{namespace}:{entity}:{id}[:v{version}][#xxhash]
 */
public class DefaultKeyGenerator implements CacheKeyGenerator {

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    @Override
    public CacheKey generate(String namespace, String entity, String id, String version, Map<String, Object> attrs) {
        return new CacheKey(namespace, entity, id, version, attrs);
    }

    @Override
    public String format(CacheKey cacheKey) {
        StringBuilder sb = new StringBuilder();
        sb.append(nullToEmpty(cacheKey.namespace())).append(":").append(nullToEmpty(cacheKey.entity())).append(":")
                .append(nullToEmpty(cacheKey.id()));
        if (cacheKey.version() != null && !cacheKey.version().isEmpty()) {
            sb.append(":v").append(cacheKey.version());
        }
        if (cacheKey.attrs() != null && !cacheKey.attrs().isEmpty()) {
            sb.append("#").append(StableHashUtils.stableHash(cacheKey.attrs()));
        }
        return sb.toString();
    }
}

