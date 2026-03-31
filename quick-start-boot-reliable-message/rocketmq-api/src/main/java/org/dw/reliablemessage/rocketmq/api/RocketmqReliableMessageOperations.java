package org.dw.reliablemessage.rocketmq.api;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqPublishSpec;

/**
 * RocketMQ provider expert API。
 */
public interface RocketmqReliableMessageOperations {

    /**
     * 按 RocketMQ 发布规格同步发送。
     *
     * @param publishSpec RocketMQ 发布规格
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(RocketmqPublishSpec<?> publishSpec);

    /**
     * 按 RocketMQ 发布规格异步发送。
     *
     * @param publishSpec RocketMQ 发布规格
     * @return 异步发送结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(RocketmqPublishSpec<?> publishSpec);
}
