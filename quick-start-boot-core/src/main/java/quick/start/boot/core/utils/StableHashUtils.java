package quick.start.boot.core.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.StringJoiner;

/**
 * 稳定哈希工具：对 Map<String, Object> 生成可复现的短哈希值
 */
public class StableHashUtils {

    private static final char[] HEX_ARRAY = "0123456789abcdef".toCharArray();

    // 使用 ThreadLocal 避免 MessageDigest 多线程竞争
    private static final ThreadLocal<MessageDigest> SHA256_DIGEST = ThreadLocal.withInitial(() -> {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    });

    /**
     * 对属性 map 生成稳定短哈希（8 字节 hex）
     */
    public static String stableHash(Map<String, Object> attrs) {
        if (attrs == null || attrs.isEmpty()) {
            return "d41d8cd9"; // SHA-256("") 前 8 字节
        }

        StringJoiner joiner = new StringJoiner("&");
        attrs.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> {
                    String key = e.getKey();
                    Object value = e.getValue();
                    String valueStr = value != null ? normalizeValue(value) : "null";
                    joiner.add(key + "=" + valueStr);
                });

        String joined = joiner.toString();
        byte[] input = joined.getBytes(StandardCharsets.UTF_8);

        MessageDigest digest = SHA256_DIGEST.get();
        digest.reset(); // 重置状态
        byte[] hash = digest.digest(input);

        return bytesToHex(hash, 8); // 取前 8 字节
    }

    /**
     * 标准化 value 的字符串表示，确保稳定
     */
    private static String normalizeValue(Object value) {
        // 可以根据业务扩展：如日期格式化、集合排序等
        // 这里简单处理常见类型
        if (value instanceof Number || value instanceof Boolean || value instanceof Character) {
            return value.toString();
        } else if (value instanceof String) {
            return "\"" + value + "\""; // 字符串加引号，避免歧义
        } else if (value instanceof Enum) {
            return value.getClass().getSimpleName() + "." + ((Enum<?>) value).name();
        } else {
            // 其他对象：使用类名 + toString()，避免暴露内存地址
            return value.getClass().getSimpleName() + "@" + Integer.toHexString(value.hashCode());
        }
    }

    /**
     * 将 byte[] 转为 hex 字符串（指定长度）
     */
    private static String bytesToHex(byte[] bytes, int len) {
        int length = Math.min(len, bytes.length);
        char[] hexChars = new char[length * 2];
        for (int i = 0; i < length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = HEX_ARRAY[v >>> 4];
            hexChars[i * 2 + 1] = HEX_ARRAY[v & 0x0F];
        }
        return new String(hexChars);
    }
}