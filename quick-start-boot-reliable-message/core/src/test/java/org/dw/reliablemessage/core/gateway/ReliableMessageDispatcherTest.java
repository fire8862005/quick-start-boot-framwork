package org.dw.reliablemessage.core.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
import org.slf4j.MDC;
import quick.start.boot.core.context.TTLContext;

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
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = new ProcessingMessageRecord(
                "digest-pulsar",
                "biz-digest-pulsar",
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

    @Test
    void shouldReturnSuccessWhenSyncRequestLogPersistenceFails() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(message)).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("persistent://public/default/demo-order-paid", 0, 1L)
        ));
        doThrow(new IllegalStateException("request-log-down")).when(producerLogStore).saveRequestLog(requestLogRecord);

        ReliableMessageSendResult sendResult = dispatcher.sendSync(message, Duration.ofSeconds(3));

        assertThat(sendResult.success()).isTrue();
        assertThat(sendResult.offset()).isEqualTo(1L);
    }

    @Test
    void shouldReturnSuccessWhenArchivePersistenceFailsAfterBrokerAck() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ArchivedMessageRecord archivedRecord = buildArchivedRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(recordFactory.buildArchivedRecord(any(ProcessingMessageRecord.class))).thenReturn(archivedRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(message)).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("persistent://public/default/demo-order-paid", 0, 2L)
        ));
        doThrow(new IllegalStateException("archive-down")).when(producerLogStore).saveArchivedRecord(archivedRecord);

        ReliableMessageSendResult sendResult = dispatcher.sendSync(message, Duration.ofSeconds(3));

        assertThat(sendResult.success()).isTrue();
        assertThat(sendResult.offset()).isEqualTo(2L);
    }

    @Test
    void shouldContinueAsyncDispatchWhenAcceptedRequestLogPersistenceFails() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendAsync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(message)).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("persistent://public/default/demo-order-paid", 0, 3L)
        ));
        doThrow(new IllegalStateException("request-log-down")).when(producerLogStore).saveRequestLog(requestLogRecord);

        ReliableMessageSendResult sendResult = dispatcher.sendAsync(message).join();

        assertThat(sendResult.success()).isTrue();
        assertThat(sendResult.offset()).isEqualTo(3L);
    }

    @Test
    void shouldRefreshDispatchingRecordWhileSendFutureIsStillRunning() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofMillis(30));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();
        CompletableFuture<TransportSendResult> sendFuture = new CompletableFuture<>();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendAsync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(producerLogStore.touchDispatchingRecord("digest-pulsar")).thenReturn(true);
        when(transportSender.send(message)).thenReturn(sendFuture);

        CompletableFuture<ReliableMessageSendResult> resultFuture = dispatcher.sendAsync(message);

        awaitAssertion(() -> verify(producerLogStore, atLeastOnce()).touchDispatchingRecord("digest-pulsar"));
        sendFuture.complete(new TransportSendResult("persistent://public/default/demo-order-paid", 0, 4L));

        assertThat(resultFuture.join().success()).isTrue();
    }

    @Test
    void shouldPropagateTtlAndMdcToDispatchHeartbeatTask() throws InterruptedException {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofMillis(30));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();
        CompletableFuture<TransportSendResult> sendFuture = new CompletableFuture<>();
        CountDownLatch heartbeatObserved = new CountDownLatch(1);
        AtomicReference<String> ttlTraceId = new AtomicReference<>();
        AtomicReference<String> mdcTraceId = new AtomicReference<>();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(eq(message), eq("sendAsync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(transportSender.send(message)).thenReturn(sendFuture);
        when(producerLogStore.touchDispatchingRecord("digest-pulsar")).thenAnswer(invocation -> {
            ttlTraceId.set(TTLContext.get("rm-dispatch-trace-id"));
            mdcTraceId.set(MDC.get("rm-dispatch-trace-id"));
            heartbeatObserved.countDown();
            return true;
        });

        TTLContext.put("rm-dispatch-trace-id", "ttl-dispatch-1");
        MDC.put("rm-dispatch-trace-id", "mdc-dispatch-1");
        try {
            CompletableFuture<ReliableMessageSendResult> resultFuture = dispatcher.sendAsync(message);

            assertThat(heartbeatObserved.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(ttlTraceId.get()).isEqualTo("ttl-dispatch-1");
            assertThat(mdcTraceId.get()).isEqualTo("mdc-dispatch-1");

            sendFuture.complete(new TransportSendResult("persistent://public/default/demo-order-paid", 0, 5L));
            assertThat(resultFuture.join().success()).isTrue();
        } finally {
            TTLContext.clear();
            MDC.clear();
        }
    }

    @Test
    void shouldReturnFailureResultWhenTransportDispatchFails() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildFailedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString(), anyString()))
                .thenReturn(requestLogRecord);
        when(transportSender.send(message)).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("send-boom")));

        ReliableMessageSendResult sendResult = dispatcher.sendSync(message, Duration.ofMillis(100));

        assertThat(sendResult.success()).isFalse();
        assertThat(sendResult.code()).isEqualTo("reliable-message.send");
        verify(producerLogStore, never()).touchDispatchingRecord("digest-pulsar");
    }

    @Test
    void shouldReturnFailureResultWhenTransportSenderThrowsSynchronously() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> message = buildMessage();
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(any())).thenAnswer(invocation -> message);
        when(recordFactory.buildProcessingRecord(message)).thenReturn(processingRecord);
        when(recordFactory.buildFailedRequestLog(eq(message), eq("sendSync"), any(Instant.class), anyInt(), anyString(), anyString()))
                .thenReturn(requestLogRecord);
        when(producerLogStore.findProcessingRecord("digest-pulsar")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(message)).thenThrow(new IllegalStateException("sync-send-boom"));

        ReliableMessageSendResult sendResult = dispatcher.sendSync(message, Duration.ofMillis(100));

        assertThat(sendResult.success()).isFalse();
        assertThat(sendResult.code()).isEqualTo("reliable-message.send");
        verify(producerLogStore, never()).touchDispatchingRecord("digest-pulsar");
        verify(producerLogStore).updateProcessingRecord(org.mockito.ArgumentMatchers.argThat(record ->
                record.status() == ReliableMessageStatus.FAIL));
    }

    @Test
    void shouldStillInvokeTransportSenderAgainWhenSameBusinessDigestRetries() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, Duration.ofSeconds(5));
        ReliableMessage<String> firstAttempt = buildMessage();
        firstAttempt.setDigest("stable-digest");
        firstAttempt.setBusinessDigest("stable-business-digest");
        ReliableMessage<String> retryAttempt = buildMessage();
        retryAttempt.setDigest("stable-digest");
        retryAttempt.setBusinessDigest("stable-business-digest");
        ProcessingMessageRecord processingRecord = buildProcessingRecord();
        ProducerRequestLogRecord requestLogRecord = buildRequestLog();

        when(normalizer.normalize(firstAttempt)).thenAnswer(invocation -> firstAttempt);
        when(normalizer.normalize(retryAttempt)).thenAnswer(invocation -> retryAttempt);
        when(recordFactory.buildProcessingRecord(firstAttempt)).thenReturn(processingRecord);
        when(recordFactory.buildProcessingRecord(retryAttempt)).thenReturn(processingRecord);
        when(recordFactory.buildAcceptedRequestLog(any(ReliableMessage.class), eq("sendSync"), any(Instant.class), anyInt(), anyString()))
                .thenReturn(requestLogRecord);
        when(producerLogStore.findProcessingRecord("stable-digest")).thenReturn(Optional.of(processingRecord));
        when(transportSender.send(any(ReliableMessage.class))).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("persistent://public/default/demo-order-paid", 0, 1L)
        ));

        ReliableMessageSendResult first = dispatcher.sendSync(firstAttempt, Duration.ofSeconds(3));
        ReliableMessageSendResult second = dispatcher.sendSync(retryAttempt, Duration.ofSeconds(3));

        assertThat(first.success()).isTrue();
        assertThat(second.success()).isTrue();
        verify(transportSender, org.mockito.Mockito.times(2)).send(any(ReliableMessage.class));
    }

    @Test
    void shouldSnapshotPublisherCompensationProfileIntoProcessingRecord() {
        MessageTransportSender transportSender = mock(MessageTransportSender.class);
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        ReliableMessageNormalizer normalizer = mock(ReliableMessageNormalizer.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = new ReliableMessageRecordFactory(digestGenerator);
        ReliableMessage<String> message = ReliableMessage.of("topic-a", "TYPE", "DEFAULT", "KEY", "payload");
        message.setDigest("digest-a");
        message.setHeader(new org.dw.reliablemessage.api.model.ReliableMessageHeader("message-a", "source-a", "source", "127.0.0.1", Instant.now()));
        org.mockito.Mockito.doReturn(message).when(normalizer).normalize(any(ReliableMessage.class));
        when(digestGenerator.serialize(message)).thenReturn("{\"payload\":\"payload\"}");
        when(transportSender.send(any(ReliableMessage.class))).thenReturn(CompletableFuture.completedFuture(
                new TransportSendResult("topic-a", 0, 1L)
        ));
        when(producerLogStore.findProcessingRecord("digest-a")).thenReturn(Optional.of(buildProcessingRecord()));
        ReliableMessageDispatcher dispatcher = newDispatcher(transportSender, producerLogStore, normalizer, digestGenerator, recordFactory, null);

        ReliableMessageSendMetadataHolder.set(new ReliableMessageSendMetadataHolder.SendMetadata(
                "orderPaid",
                "kafka",
                Duration.ofSeconds(30),
                Duration.ofMinutes(2),
                7
        ));
        try {
            dispatcher.sendSync(message, Duration.ofSeconds(3));
        } finally {
            ReliableMessageSendMetadataHolder.clear();
        }

        verify(producerLogStore).saveProcessingRecord(org.mockito.ArgumentMatchers.argThat(record ->
                Duration.ofSeconds(30).equals(record.readyResendDelay())
                        && Duration.ofMinutes(2).equals(record.deadAfter())
                        && Integer.valueOf(7).equals(record.maxRetryTimes())));
    }

    private ReliableMessageDispatcher newDispatcher(MessageTransportSender transportSender,
                                                    ProducerLogStore producerLogStore,
                                                    ReliableMessageNormalizer normalizer,
                                                    ReliableMessageDigestGenerator digestGenerator,
                                                    ReliableMessageRecordFactory recordFactory,
                                                    Duration heartbeatInterval) {
        return new ReliableMessageDispatcher(
                transportSender,
                producerLogStore,
                normalizer,
                digestGenerator,
                recordFactory,
                Duration.ofSeconds(5),
                heartbeatInterval,
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );
    }

    private ProcessingMessageRecord buildProcessingRecord() {
        return new ProcessingMessageRecord(
                "digest-pulsar",
                "biz-digest-pulsar",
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
    }

    private ArchivedMessageRecord buildArchivedRecord() {
        return new ArchivedMessageRecord(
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
    }

    private ProducerRequestLogRecord buildRequestLog() {
        return new ProducerRequestLogRecord(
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
    }

    private void awaitAssertion(Runnable assertion) {
        long deadline = System.currentTimeMillis() + 3_000L;
        AssertionError lastAssertionError = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                assertion.run();
                return;
            } catch (AssertionError assertionError) {
                lastAssertionError = assertionError;
                try {
                    Thread.sleep(25L);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        if (lastAssertionError != null) {
            throw lastAssertionError;
        }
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
