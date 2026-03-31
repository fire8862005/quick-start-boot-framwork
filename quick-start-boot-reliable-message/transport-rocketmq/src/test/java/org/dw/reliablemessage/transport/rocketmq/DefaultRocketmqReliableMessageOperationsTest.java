package org.dw.reliablemessage.transport.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqPublishSpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * RocketMQ expert API 测试。
 */
class DefaultRocketmqReliableMessageOperationsTest {

    @Test
    void shouldDelegateSyncSendToReliableMessageGateway() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        DefaultRocketmqReliableMessageOperations operations = new DefaultRocketmqReliableMessageOperations(gateway);

        operations.sendSync(RocketmqPublishSpec.<String>builder()
                .topic("demo-topic")
                .tag("order-paid")
                .messageGroup("group-a")
                .type("ORDER_PAID")
                .subtype("EXPERT")
                .messageKey("ORD-1")
                .payload("payload")
                .sourceSystem("test")
                .timeout(Duration.ofSeconds(3))
                .build());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ReliableMessage<String>> messageCaptor = ArgumentCaptor.forClass(ReliableMessage.class);
        verify(gateway).sendSync(messageCaptor.capture(), eq(Duration.ofSeconds(3)));
        assertThat(messageCaptor.getValue().getTopic()).startsWith("rocketmq://");
        assertThat(messageCaptor.getValue().getType()).isEqualTo("ORDER_PAID");
    }

    @Test
    void shouldExposePropertiesInRocketmqSendContextDuringGatewaySend() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendSync(any(ReliableMessage.class), any(Duration.class))).thenAnswer(invocation -> {
            RocketmqSendContextHolder.RocketmqSendContext context = RocketmqSendContextHolder.get();
            assertThat(context).isNotNull();
            assertThat(context.properties()).isEqualTo(Map.of("x-demo", "header"));
            return ReliableMessageSendResult.success("digest", 0, 1L);
        });
        DefaultRocketmqReliableMessageOperations operations = new DefaultRocketmqReliableMessageOperations(gateway);

        operations.sendSync(RocketmqPublishSpec.<String>builder()
                .topic("demo-topic")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .property("x-demo", "header")
                .timeout(Duration.ofSeconds(3))
                .build());

        assertThat(RocketmqSendContextHolder.get()).isNull();
    }

    @Test
    void shouldDelegateAsyncSendToReliableMessageGateway() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendAsync(any(ReliableMessage.class)))
                .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success("digest", 0, 1L)));
        DefaultRocketmqReliableMessageOperations operations = new DefaultRocketmqReliableMessageOperations(gateway);

        operations.sendAsync(RocketmqPublishSpec.<String>builder()
                .topic("demo-topic")
                .type("ORDER_PAID")
                .messageKey("ORD-2")
                .payload("payload")
                .build());

        verify(gateway).sendAsync(any(ReliableMessage.class));
    }
}
