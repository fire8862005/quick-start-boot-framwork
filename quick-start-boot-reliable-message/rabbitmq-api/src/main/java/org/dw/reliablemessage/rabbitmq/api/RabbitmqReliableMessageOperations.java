package org.dw.reliablemessage.rabbitmq.api;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqPublishSpec;

/**
 * RabbitMQ provider expert API。
 */
public interface RabbitmqReliableMessageOperations {

    /**
     * 按 RabbitMQ 发布规格同步发送。
     *
     * @param publishSpec RabbitMQ 发布规格
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(RabbitmqPublishSpec<?> publishSpec);

    /**
     * 按 RabbitMQ 发布规格异步发送。
     *
     * @param publishSpec RabbitMQ 发布规格
     * @return 异步发送结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(RabbitmqPublishSpec<?> publishSpec);
}
