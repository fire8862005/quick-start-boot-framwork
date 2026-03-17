package org.dw.mqtt.benchmark.load;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.benchmark.app.BenchmarkMetricsCollector;
import org.dw.mqtt.benchmark.app.BenchmarkProtocolAdapter;
import org.dw.mqtt.benchmark.app.MqttBenchmarkApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * benchmark 应用上下文句柄。
 * <p>
 * 每次场景执行都会单独拉起一个最小 Spring Boot 上下文，
 * 这样 transport 自动配置、协议适配器和处理器都走真实装配流程，
 * 但不会把业务 HTTP 端口、数据库等额外依赖引入压测结果。
 */
public class MqttBenchmarkServer implements AutoCloseable {

    private final ConfigurableApplicationContext applicationContext;
    private final BenchmarkMetricsCollector metricsCollector;
    private final MqttTransportClient mqttTransportClient;

    private MqttBenchmarkServer(ConfigurableApplicationContext applicationContext,
                                BenchmarkMetricsCollector metricsCollector,
                                MqttTransportClient mqttTransportClient) {
        this.applicationContext = applicationContext;
        this.metricsCollector = metricsCollector;
        this.mqttTransportClient = mqttTransportClient;
    }

    public static MqttBenchmarkServer start(MqttBenchmarkScenario scenario, String brokerUri) {
        ConfigurableApplicationContext applicationContext = new SpringApplicationBuilder(MqttBenchmarkApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties(scenario, brokerUri))
                .run();
        return new MqttBenchmarkServer(
                applicationContext,
                applicationContext.getBean(BenchmarkMetricsCollector.class),
                applicationContext.getBean(MqttTransportClient.class));
    }

    public void awaitReady(Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (mqttTransportClient.isConnected()) {
                try {
                    // transport 刚返回 connected 时，订阅动作可能还在完成中，
                    // 这里额外等 1 秒，避免 publisher 抢跑导致前几条消息丢给“尚未就绪”的 inbound。
                    Thread.sleep(1000L);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            try {
                Thread.sleep(200L);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IllegalStateException("benchmark 应用在规定时间内未完成 MQTT 连接与订阅");
    }

    public BenchmarkMetricsCollector metricsCollector() {
        return metricsCollector;
    }

    @Override
    public void close() {
        applicationContext.close();
    }

    private static Map<String, Object> properties(MqttBenchmarkScenario scenario, String brokerUri) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("spring.main.banner-mode", "off");
        properties.put("logging.level.root", "WARN");
        properties.put("spring.mqtt.connection.protocol-version", scenario.transport().protocolVersion());
        // 四套 transport 的自动配置都在类路径上，必须显式排除非目标实现，
        // 否则 benchmark 结果会掺杂多套客户端同时装配的影响。
        properties.put("spring.autoconfigure.exclude", scenario.transport().springAutoConfigurationExcludes());
        properties.put("spring.mqtt.connection.uris[0]", brokerUri);
        properties.put("spring.mqtt.connection.connection-timeout", 5);
        properties.put("spring.mqtt.connection.automatic-reconnect", false);
        properties.put("spring.mqtt.connection.clean-session", true);
        properties.put("spring.mqtt.inbound.enabled", true);
        properties.put("spring.mqtt.inbound.client-id", "mqtt-benchmark-inbound-" + suffix);
        properties.put("spring.mqtt.inbound.subscriptions[0].topic", BenchmarkProtocolAdapter.INBOUND_TOPIC_PATTERN);
        properties.put("spring.mqtt.inbound.subscriptions[0].qos", scenario.qos());
        properties.put("spring.mqtt.inbound.allowed-topic-patterns[0]", BenchmarkProtocolAdapter.INBOUND_TOPIC_PATTERN);
        properties.put("spring.mqtt.inbound.max-payload-size", scenario.messageSizeBytes());
        properties.put("spring.mqtt.inbound.max-messages-per-second", 0);
        properties.put("spring.mqtt.inbound.auto-startup", true);
        // 首版 benchmark 只测“入站单向上报”，因此显式关闭 outbound，避免无关 bean 初始化。
        properties.put("spring.mqtt.outbound.enabled", false);
        return properties;
    }
}
