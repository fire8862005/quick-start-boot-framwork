package org.dw.reliablemessage.benchmark.load;

import java.util.Locale;

/**
 * benchmark provider 枚举。
 */
public enum ReliableMessageBenchmarkProvider {
    KAFKA("kafka"),
    PULSAR("pulsar"),
    RABBITMQ("rabbitmq"),
    ROCKETMQ("rocketmq");

    private final String id;

    ReliableMessageBenchmarkProvider(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ReliableMessageBenchmarkProvider from(String value) {
        String text = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (text) {
            case "", "kafka" -> KAFKA;
            case "pulsar" -> PULSAR;
            case "rabbitmq" -> RABBITMQ;
            case "rocketmq" -> ROCKETMQ;
            default -> throw new IllegalArgumentException("未知的 benchmark provider: " + value);
        };
    }
}
