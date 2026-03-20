package org.dw.reliablemessage.sample.producer;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.kafka.api.hook.KafkaProducerRecordHook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Kafka producer Hook 示例配置。
 * <p>
 * 这里演示当统一主路径和 Kafka expert API 还覆盖不到某项横切能力时，
 * 如何通过受控 Hook 在框架主链路内部补充 Kafka record 定制。
 */
@Configuration
public class KafkaProducerHookConfiguration {

    @Bean
    public KafkaProducerRecordHook sampleKafkaProducerRecordHook() {
        return new SampleKafkaProducerRecordHook();
    }

    /**
     * 示例 Hook：补一份 sample 标识 header，方便通过原生 Kafka 工具观察 Hook 是否生效。
     */
    static class SampleKafkaProducerRecordHook implements KafkaProducerRecordHook {

        @Override
        public void customize(ProducerRecord<String, String> record,
                              ReliableMessage<?> message) {
            record.headers().add("x-reliable-message-sample", "kafka-producer-sample".getBytes(StandardCharsets.UTF_8));
        }
    }
}
