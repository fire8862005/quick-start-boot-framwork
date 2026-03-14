package org.dw.netty.benchmark;

/**
 * benchmark 场景业务模式。
 */
public enum BenchmarkMode {
    COMMAND("command"),
    REQUEST("request");

    private final String propertyValue;

    BenchmarkMode(String propertyValue) {
        this.propertyValue = propertyValue;
    }

    public String propertyValue() {
        return propertyValue;
    }
}
