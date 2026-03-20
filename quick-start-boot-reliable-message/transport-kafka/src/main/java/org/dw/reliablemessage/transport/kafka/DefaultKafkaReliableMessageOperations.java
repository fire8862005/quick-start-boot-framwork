package org.dw.reliablemessage.transport.kafka;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.kafka.api.KafkaReliableMessageOperations;
import org.dw.reliablemessage.kafka.api.spec.KafkaPublishSpec;

/**
 * Kafka provider expert API 默认实现。
 * <p>
 * 这里仍然通过框架统一 Gateway 发消息，保证 digest、日志、补偿等可靠语义不被绕开。
 */
public class DefaultKafkaReliableMessageOperations implements KafkaReliableMessageOperations {

    private final ReliableMessageGateway reliableMessageGateway;

    public DefaultKafkaReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        this.reliableMessageGateway = reliableMessageGateway;
    }

    @Override
    public ReliableMessageSendResult sendSync(KafkaPublishSpec<?> publishSpec) {
        KafkaSendContextHolder.set(new KafkaSendContextHolder.KafkaSendContext(
                publishSpec.getPartition(),
                publishSpec.getHeaders()
        ));
        try {
            if (publishSpec.getTimeout() != null) {
                return reliableMessageGateway.sendSync(publishSpec.toReliableMessage(), publishSpec.getTimeout());
            }
            return reliableMessageGateway.sendSync(publishSpec.toReliableMessage());
        } finally {
            KafkaSendContextHolder.clear();
        }
    }

    @Override
    public CompletableFuture<ReliableMessageSendResult> sendAsync(KafkaPublishSpec<?> publishSpec) {
        KafkaSendContextHolder.set(new KafkaSendContextHolder.KafkaSendContext(
                publishSpec.getPartition(),
                publishSpec.getHeaders()
        ));
        try {
            return reliableMessageGateway.sendAsync(publishSpec.toReliableMessage());
        } finally {
            KafkaSendContextHolder.clear();
        }
    }
}
