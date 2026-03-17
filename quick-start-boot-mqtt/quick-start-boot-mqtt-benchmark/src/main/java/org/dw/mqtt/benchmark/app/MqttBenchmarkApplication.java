package org.dw.mqtt.benchmark.app;

import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * MQTT benchmark 最小启动应用。
 */
@SpringBootApplication(proxyBeanMethods = false)
public class MqttBenchmarkApplication {

    public static void main(String[] args) {
        SpringApplication.run(MqttBenchmarkApplication.class, args);
    }

    @Bean
    public BenchmarkMetricsCollector benchmarkMetricsCollector() {
        return new BenchmarkMetricsCollector();
    }

    @Bean
    public BusinessProtocolAdapter<BenchmarkInboundMessage> benchmarkProtocolAdapter() {
        return new BenchmarkProtocolAdapter();
    }

    @Bean
    public ProtocolMessageHandler<BenchmarkInboundMessage> benchmarkMessageHandler(BenchmarkMetricsCollector collector) {
        return new BenchmarkMessageHandler(collector);
    }

    @Bean
    public BenchmarkFailureListener benchmarkFailureListener(BenchmarkMetricsCollector collector) {
        return new BenchmarkFailureListener(collector);
    }
}
