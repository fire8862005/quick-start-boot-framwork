package org.dw.reliablemessage.kafka.api.hook;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * Kafka producer record Hook。
 * <p>
 * 这是 provider-specific 的受控 Hook。
 * <p>
 * 它运行在框架主链路内部，用于补充少量横切 Kafka 能力，例如观测 header。
 * 为了不让业务在 Hook 里改掉 topic / key / payload 这类会破坏 digest、日志和补偿语义的核心字段，
 * 这里固定只允许在“已经标准化好的 record”上做增量定制。
 * 典型用途是补 Kafka header，而不是承载业务主发送语义。
 */
@FunctionalInterface
public interface KafkaProducerRecordHook {

    /**
     * 定制 Kafka producer record。
     *
     * @param record  当前待发送 record
     * @param message 框架内标准化后的可靠消息
     */
    void customize(ProducerRecord<String, String> record,
                   ReliableMessage<?> message);
}
