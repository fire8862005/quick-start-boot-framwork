package org.dw.reliablemessage.benchmark.app;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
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
                .subscriptionType(resolveSubscriptionType(properties))
                .concurrency(properties.getListenerConcurrency())
                .timeout(Duration.ofSeconds(30))
                .build();
    }

    @Bean
    public Declarables benchmarkRabbitmqDeclarables(ReliableMessageBenchmarkProperties properties) {
        if (properties.getTopic() == null || !properties.getTopic().startsWith("rabbitmq://")) {
            return new Declarables();
        }
        RabbitmqDestination destination = RabbitmqDestination.parse(properties.getTopic()).requireConsumerDestination();
        TopicExchange exchange = new TopicExchange(destination.exchange(), true, false);
        Queue queue = new Queue(destination.queue(), true);
        String bindingKey = destination.bindingKey().isBlank() ? destination.routingKey() : destination.bindingKey();
        return new Declarables(
                exchange,
                queue,
                BindingBuilder.bind(queue).to(exchange).with(bindingKey)
        );
    }

    private String resolveSubscriptionType(ReliableMessageBenchmarkProperties properties) {
        String topic = properties.getTopic();
        if (topic == null) {
            return "";
        }
        // benchmark 的 Pulsar 场景会按 partitioned topic 运行，并允许并发 listener，
        // 因此这里固定使用 SHARED，避免并发度大于 1 时落到 Exclusive 导致启动校验失败。
        if (topic.startsWith("persistent://") || topic.startsWith("non-persistent://")) {
            return "SHARED";
        }
        return "";
    }
}
