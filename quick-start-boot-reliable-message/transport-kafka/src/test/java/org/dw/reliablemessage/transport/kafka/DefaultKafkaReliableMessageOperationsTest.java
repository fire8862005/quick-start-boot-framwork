package org.dw.reliablemessage.transport.kafka;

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
import org.dw.reliablemessage.kafka.api.spec.KafkaPublishSpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Kafka expert API 测试。
 */
class DefaultKafkaReliableMessageOperationsTest {

    @Test
    void shouldDelegateSyncSendToReliableMessageGateway() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendSync(any(ReliableMessage.class), any(Duration.class)))
                .thenReturn(ReliableMessageSendResult.success("digest", 0, 1L));
        DefaultKafkaReliableMessageOperations operations = new DefaultKafkaReliableMessageOperations(gateway);

        operations.sendSync(KafkaPublishSpec.<String>builder()
                .topic("topic-a")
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
        assertThat(messageCaptor.getValue().getTopic()).isEqualTo("topic-a");
        assertThat(messageCaptor.getValue().getType()).isEqualTo("ORDER_PAID");
        assertThat(messageCaptor.getValue().getSubtype()).isEqualTo("EXPERT");
        assertThat(messageCaptor.getValue().getMessageKey()).isEqualTo("ORD-1");
        assertThat(messageCaptor.getValue().getHeader().sourceSystem()).isEqualTo("test");
    }

    @Test
    void shouldExposeHeadersInKafkaSendContextDuringGatewaySend() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendSync(any(ReliableMessage.class), any(Duration.class))).thenAnswer(invocation -> {
            KafkaSendContextHolder.KafkaSendContext context = KafkaSendContextHolder.get();
            assertThat(context).isNotNull();
            assertThat(context.partition()).isEqualTo(2);
            assertThat(context.headers()).isEqualTo(Map.of("x-demo", "header"));
            return ReliableMessageSendResult.success("digest", 2, 1L);
        });
        DefaultKafkaReliableMessageOperations operations = new DefaultKafkaReliableMessageOperations(gateway);

        operations.sendSync(KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .partition(2)
                .header("x-demo", "header")
                .timeout(Duration.ofSeconds(3))
                .build());

        assertThat(KafkaSendContextHolder.get()).isNull();
    }

    @Test
    void shouldExposeBatchHeadersInKafkaSendContextDuringGatewaySend() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendSync(any(ReliableMessage.class), any(Duration.class))).thenAnswer(invocation -> {
            KafkaSendContextHolder.KafkaSendContext context = KafkaSendContextHolder.get();
            assertThat(context).isNotNull();
            assertThat(context.headers()).containsEntry("x-a", "1");
            assertThat(context.headers()).containsEntry("x-b", "2");
            return ReliableMessageSendResult.success("digest", 0, 1L);
        });
        DefaultKafkaReliableMessageOperations operations = new DefaultKafkaReliableMessageOperations(gateway);

        operations.sendSync(KafkaPublishSpec.<String>builder()
                .topic("topic-a")
                .type("ORDER_PAID")
                .messageKey("ORD-1")
                .payload("payload")
                .headers(java.util.Map.of("x-a", "1", "x-b", "2"))
                .timeout(Duration.ofSeconds(3))
                .build());

        assertThat(KafkaSendContextHolder.get()).isNull();
    }

    @Test
    void shouldDelegateAsyncSendToReliableMessageGateway() {
        ReliableMessageGateway gateway = mock(ReliableMessageGateway.class);
        when(gateway.sendAsync(any(ReliableMessage.class)))
                .thenReturn(CompletableFuture.completedFuture(ReliableMessageSendResult.success("digest", 0, 1L)));
        DefaultKafkaReliableMessageOperations operations = new DefaultKafkaReliableMessageOperations(gateway);

        operations.sendAsync(KafkaPublishSpec.<String>builder()
                .topic("topic-b")
                .type("INVENTORY_SYNC")
                .messageKey("ORD-2")
                .payload("payload")
                .build());

        verify(gateway).sendAsync(any(ReliableMessage.class));
    }
}
