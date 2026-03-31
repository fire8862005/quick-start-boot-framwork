package org.dw.reliablemessage.transport.rabbitmq;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rabbitmq.api.RabbitmqReliableMessageOperations;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqPublishSpec;

/**
 * RabbitMQ expert API 默认实现。
 */
public class DefaultRabbitmqReliableMessageOperations implements RabbitmqReliableMessageOperations {

    private final ReliableMessageGateway reliableMessageGateway;

    public DefaultRabbitmqReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = Objects.requireNonNull(reliableMessageGateway, "reliableMessageGateway must not be null");
    }

    @Override
    public ReliableMessageSendResult sendSync(RabbitmqPublishSpec<?> publishSpec) {
        Objects.requireNonNull(publishSpec, "publishSpec must not be null");
        RabbitmqSendContextHolder.set(new RabbitmqSendContextHolder.RabbitmqSendContext(publishSpec.getHeaders()));
        try {
            return reliableMessageGateway.sendSync(
                    publishSpec.toReliableMessage(),
                    publishSpec.getTimeout()
            );
        } finally {
            RabbitmqSendContextHolder.clear();
        }
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(RabbitmqPublishSpec<?> publishSpec) {
        Objects.requireNonNull(publishSpec, "publishSpec must not be null");
        RabbitmqSendContextHolder.set(new RabbitmqSendContextHolder.RabbitmqSendContext(publishSpec.getHeaders()));
        try {
            return reliableMessageGateway.sendAsync(publishSpec.toReliableMessage());
        } finally {
            RabbitmqSendContextHolder.clear();
        }
    }
}
