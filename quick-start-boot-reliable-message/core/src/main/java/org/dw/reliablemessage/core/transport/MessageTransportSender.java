package org.dw.reliablemessage.core.transport;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 消息传输发送端口。
 */
public interface MessageTransportSender {

    /**
     * 发送消息到具体传输层。
     *
     * @param message 可靠消息
     * @return 传输层结果
     */
    CompletableFuture<TransportSendResult> send(ReliableMessage<?> message);
}
