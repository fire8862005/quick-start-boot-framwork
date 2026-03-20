package org.dw.reliablemessage.kafka.api;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.kafka.api.spec.KafkaPublishSpec;

/**
 * Kafka provider expert API。
 * <p>
 * 这一层允许业务显式使用 Kafka 主要术语，
 * 但发送仍然要走可靠消息框架主链路，而不是直接绕过框架调用原生 SDK。
 */
public interface KafkaReliableMessageOperations {

    /**
     * 按 Kafka 发布规格同步发送。
     *
     * @param publishSpec Kafka 发布规格
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(KafkaPublishSpec<?> publishSpec);

    /**
     * 按 Kafka 发布规格异步发送。
     *
     * @param publishSpec Kafka 发布规格
     * @return 异步发送结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(KafkaPublishSpec<?> publishSpec);
}
