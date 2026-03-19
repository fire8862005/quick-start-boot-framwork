package org.dw.reliablemessage.api.gateway;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;

/**
 * 可靠消息发送网关。
 */
public interface ReliableMessageGateway {

    /**
     * 同步发送，使用默认超时时间。
     *
     * @param message 可靠消息
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(ReliableMessage<?> message);

    /**
     * 同步发送，并指定超时时间。
     *
     * @param message 可靠消息
     * @param timeout 超时时间
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout);

    /**
     * 异步发送。
     *
     * @param message 可靠消息
     * @return 异步结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message);
}
