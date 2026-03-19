package org.dw.reliablemessage.benchmark.app;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 可靠消息 benchmark 应用。
 */
@SpringBootApplication
@EnableConfigurationProperties(ReliableMessageBenchmarkProperties.class)
public class ReliableMessageBenchmarkApplication {

    @Bean
    public ListenerDefinition benchmarkMessageListenerDefinition(ReliableMessageBenchmarkProperties properties) {
        return ListenerDefinition.forHandler("benchmarkMessageHandler", BenchmarkMessagePayload.class)
                .id("benchmarkMessageHandler")
                .topic(properties.getTopic())
                .group(properties.getGroup())
                .concurrency(properties.getListenerConcurrency())
                .timeout(Duration.ofSeconds(30))
                .build();
    }
}
