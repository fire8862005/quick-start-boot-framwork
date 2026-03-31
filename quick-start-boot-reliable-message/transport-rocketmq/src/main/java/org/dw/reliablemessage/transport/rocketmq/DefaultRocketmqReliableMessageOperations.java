package org.dw.reliablemessage.transport.rocketmq;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rocketmq.api.RocketmqReliableMessageOperations;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqPublishSpec;

/**
 * RocketMQ expert API 默认实现。
 */
public class DefaultRocketmqReliableMessageOperations implements RocketmqReliableMessageOperations {

    private final ReliableMessageGateway reliableMessageGateway;

    public DefaultRocketmqReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = Objects.requireNonNull(reliableMessageGateway, "reliableMessageGateway must not be null");
    }

    @Override
    public ReliableMessageSendResult sendSync(RocketmqPublishSpec<?> publishSpec) {
        Objects.requireNonNull(publishSpec, "publishSpec must not be null");
        RocketmqSendContextHolder.set(new RocketmqSendContextHolder.RocketmqSendContext(publishSpec.getProperties()));
        try {
            return reliableMessageGateway.sendSync(
                    publishSpec.toReliableMessage(),
                    publishSpec.getTimeout()
            );
        } finally {
            RocketmqSendContextHolder.clear();
        }
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(RocketmqPublishSpec<?> publishSpec) {
        Objects.requireNonNull(publishSpec, "publishSpec must not be null");
        RocketmqSendContextHolder.set(new RocketmqSendContextHolder.RocketmqSendContext(publishSpec.getProperties()));
        try {
            return reliableMessageGateway.sendAsync(publishSpec.toReliableMessage());
        } finally {
            RocketmqSendContextHolder.clear();
        }
    }
}
