package org.dw.reliablemessage.core.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.junit.jupiter.api.Test;

/**
 * 可靠消息发送分发器测试。
 */
class ReliableMessageDispatcherTest {

    @Test
    void shouldAcceptTransportSendSuccessWithoutOffset() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = new ReliableMessageDispatcher(
                transportSender,
                producerLogStore,
                normalizer,
                digestGenerator,
                recordFactory,
                Duration.ofSeconds(5),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = new ProcessingMessageRecord(
                "digest-pulsar",
                "message-1",
                0,
                "message-1",
                "persistent://public/default/demo-order-paid",
                null,
                null,
                "ORDER_PAID",
                "DEFAULT",
                "ORD-1",
                0,
                false,
                ReliableMessageStatus.READY,
                ProcessingMessageRecord.STATE_DISPATCHING,
                "{\"payload\":\"ok\"}",
                null,
                null,
                Instant.now(),
                Instant.now()
        );
        ArchivedMessageRecord archivedRecord = new ArchivedMessageRecord(
                "digest-pulsar",
                null,
                "message-1",
                "message-1",
                "persistent://public/default/demo-order-paid",
                0,
                null,
                null,
                "ORDER_PAID",
                "DEFAULT",
                "ORD-1",
                false,
                ReliableMessageStatus.NORMAL,
                "{\"payload\":\"ok\"}",
                Instant.now(),
                Instant.now()
        );
        ProducerRequestLogRecord requestLogRecord = new ProducerRequestLogRecord(
                "req-1",
                "sendSync",
                "node-1",
                "digest-pulsar",
                "message-1",
                "message-1",
                "persistent://public/default/demo-order-paid",
                "pulsar-sample",
                "127.0.0.1",
                "ORDER_PAID",
                "DEFAULT",
                "ORD-1",
                ReliableMessageStatus.READY,
                "{}",
                "0",
                "OK",
                Instant.now(),
                1,
                Instant.now()
        );
        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(recordFactory.buildFailedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString(), anyString()))
                .thenReturn(requestLogRecord);
        when(recordFactory.buildArchivedRecord(any(ProcessingMessageRecord.class))).thenReturn(archivedRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(message)).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("persistent://public/default/demo-order-paid", 0, null)
        ));

        ReliableMessageSendResult sendResult = dispatcher.sendSync(message, Duration.ofSeconds(3));

        assertThat(sendResult.success()).isTrue();
        assertThat(sendResult.partition()).isEqualTo(0);
        assertThat(sendResult.offset()).isNull();
        verify(producerLogStore).updateProcessingRecord(org.mockito.ArgumentMatchers.argThat(record ->
                record.partition() == 0
                        && record.offset() == null
                        && record.status() == ReliableMessageStatus.NORMAL
                        && ProcessingMessageRecord.STATE_TERMINAL.equals(record.state())));
        verify(producerLogStore).saveArchivedRecord(archivedRecord);
        verify(producerLogStore).deleteProcessingRecord("digest-pulsar");
    }

    private ReliableMessage<String> buildMessage() {
        ReliableMessage<String> message = ReliableMessage.of(
                "persistent://public/default/demo-order-paid",
                "ORDER_PAID",
                "DEFAULT",
                "ORD-1",
                "payload"
        );
        message.setDigest("digest-pulsar");
        message.setStatus(ReliableMessageStatus.READY);
        message.setHeader(new ReliableMessageHeader(
                "message-1",
                "message-1",
                "pulsar-sample",
                "127.0.0.1",
                Instant.now()
        ));
        return message;
    }
}
