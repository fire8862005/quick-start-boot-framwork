package org.dw.reliablemessage.core.gateway;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;

/**
 * 默认可靠消息网关。
 */
public class DefaultReliableMessageGateway implements ReliableMessageGateway {

    private final ReliableMessageDispatcher dispatcher;

    private final Duration defaultTimeout;

    public DefaultReliableMessageGateway(ReliableMessageDispatcher dispatcher, Duration defaultTimeout) {
        this.dispatcher = dispatcher;
        this.defaultTimeout = defaultTimeout;
    }

    @Override
    public ReliableMessageSendResult sendSync(ReliableMessage<?> message) {
        return sendSync(message, defaultTimeout);
    }

    @Override
    public ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout) {
        return dispatcher.sendSync(Objects.requireNonNull(message, "message must not be null"), timeout);
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message) {
        return dispatcher.sendAsync(Objects.requireNonNull(message, "message must not be null"));
    }

}
