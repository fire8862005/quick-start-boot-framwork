package org.dw.mqtt.benchmark.load;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * MQTT benchmark 传输实现类型。
 */
public enum MqttBenchmarkTransport {

    PAHO_V3("paho-v3", "v3",
            "org.dw.mqtt.transport.paho.v3.config.MqttV3AutoConfiguration"),
    PAHO_V5("paho-v5", "v5",
            "org.dw.mqtt.transport.paho.v5.config.MqttV5AutoConfiguration"),
    SPRING_INTEGRATION_V3("spring-integration-v3", "v3",
            "org.dw.mqtt.transport.spring.integration.v3.config.MqttV3AutoConfiguration"),
    SPRING_INTEGRATION_V5("spring-integration-v5", "v5",
            "org.dw.mqtt.transport.spring.integration.v5.config.MqttV5AutoConfiguration");

    private static final List<String> ALL_AUTO_CONFIGURATIONS = Arrays.stream(values())
            .map(transport -> transport.autoConfigurationClassName)
            .toList();

    private final String propertyValue;
    private final String protocolVersion;
    private final String autoConfigurationClassName;

    MqttBenchmarkTransport(String propertyValue, String protocolVersion, String autoConfigurationClassName) {
        this.propertyValue = propertyValue;
        this.protocolVersion = protocolVersion;
        this.autoConfigurationClassName = autoConfigurationClassName;
    }

    public String propertyValue() {
        return propertyValue;
    }

    public String protocolVersion() {
        return protocolVersion;
    }

    /**
     * 仅保留当前待测 transport，其余实现全部排除出自动配置。
     */
    public String springAutoConfigurationExcludes() {
        return ALL_AUTO_CONFIGURATIONS.stream()
                .filter(candidate -> !candidate.equals(autoConfigurationClassName))
                .collect(Collectors.joining(","));
    }

    /**
     * 解析 benchmark.transport 配置。
     */
    public static MqttBenchmarkTransport fromPropertyValue(String raw) {
        for (MqttBenchmarkTransport transport : values()) {
            if (transport.propertyValue.equalsIgnoreCase(raw)) {
                return transport;
            }
        }
        throw new IllegalArgumentException("benchmark.transport 仅支持 paho-v3、paho-v5、spring-integration-v3、spring-integration-v5");
    }
}
