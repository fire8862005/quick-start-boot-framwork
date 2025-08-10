package org.dw.cache.spi.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.StringJoiner;

import org.dw.cache.spi.CacheKeyGenerator;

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
    public String generate(String namespace, String entity, String id, String version, Map<String, Object> attrs) {
        StringBuilder sb = new StringBuilder();
        sb.append(nullToEmpty(namespace)).append(":").append(nullToEmpty(entity)).append(":").append(nullToEmpty(id));
        if (version != null && !version.isEmpty()) {
            sb.append(":v").append(version);
        }
        if (attrs != null && !attrs.isEmpty()) {
            sb.append("#").append(stableHash(attrs));
        }
        return sb.toString();
    }
}

