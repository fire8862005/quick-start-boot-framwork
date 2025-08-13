package org.dw.cache.spi.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.StringJoiner;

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

    private static String stableHash(Map<String, Object> attrs) {
        StringJoiner joiner = new StringJoiner("&");
        attrs.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> joiner.add(e.getKey() + "=" + e.getValue()));
        byte[] input = joiner.toString().getBytes(StandardCharsets.UTF_8);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input);
            // 取前 8 字节为短 hash，便于可读
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 8 && i < digest.length; i++) {
                String h = Integer.toHexString((digest[i] & 0xFF) | 0x100).substring(1);
                hex.append(h);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            // 不应发生，回退简单 hashCode
            return Integer.toHexString(joiner.toString().hashCode());
        }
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

