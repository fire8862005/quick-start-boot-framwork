package org.dw.netty.benchmark;

/**
 * benchmark 场景协议类型。
 */
public enum BenchmarkProtocol {
    JSON("json"),
    STRING("string");

    private final String propertyValue;

    BenchmarkProtocol(String propertyValue) {
        this.propertyValue = propertyValue;
    }

    public String propertyValue() {
        return propertyValue;
    }
}
