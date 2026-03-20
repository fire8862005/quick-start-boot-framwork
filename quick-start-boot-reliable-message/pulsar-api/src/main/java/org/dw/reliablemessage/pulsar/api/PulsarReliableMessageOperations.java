package org.dw.reliablemessage.pulsar.api;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.pulsar.api.spec.PulsarPublishSpec;

/**
 * Pulsar provider expert API 设计契约。
 * <p>
 * 当前模块只提供面向未来 transport 的设计入口，不包含运行时实现。
 */
public interface PulsarReliableMessageOperations {

    /**
     * 按 Pulsar 发布规格同步发送。
     *
     * @param publishSpec Pulsar 发布规格
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(PulsarPublishSpec<?> publishSpec);

    /**
     * 按 Pulsar 发布规格异步发送。
     *
     * @param publishSpec Pulsar 发布规格
     * @return 异步发送结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(PulsarPublishSpec<?> publishSpec);
}
