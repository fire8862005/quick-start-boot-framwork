package org.dw.reliablemessage.transport.pulsar;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.pulsar.api.PulsarReliableMessageOperations;
import org.dw.reliablemessage.pulsar.api.spec.PulsarPublishSpec;

/**
 * Pulsar provider expert API 默认实现。
 * <p>
 * 这一层仍然通过框架统一 Gateway 发消息，保证 digest、日志、补偿等可靠语义不被绕开。
 */
public class DefaultPulsarReliableMessageOperations implements PulsarReliableMessageOperations {

    private final ReliableMessageGateway reliableMessageGateway;

    public DefaultPulsarReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    @Override
    public ReliableMessageSendResult sendSync(PulsarPublishSpec<?> publishSpec) {
        PulsarSendContextHolder.set(new PulsarSendContextHolder.PulsarSendContext(publishSpec.getProperties()));
        try {
            if (publishSpec.getTimeout() != null) {
                return reliableMessageGateway.sendSync(publishSpec.toReliableMessage(), publishSpec.getTimeout());
            }
            return reliableMessageGateway.sendSync(publishSpec.toReliableMessage());
        }
        finally {
            PulsarSendContextHolder.clear();
        }
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(PulsarPublishSpec<?> publishSpec) {
        PulsarSendContextHolder.set(new PulsarSendContextHolder.PulsarSendContext(publishSpec.getProperties()));
        try {
            return reliableMessageGateway.sendAsync(publishSpec.toReliableMessage());
        }
        finally {
            PulsarSendContextHolder.clear();
        }
    }

}
