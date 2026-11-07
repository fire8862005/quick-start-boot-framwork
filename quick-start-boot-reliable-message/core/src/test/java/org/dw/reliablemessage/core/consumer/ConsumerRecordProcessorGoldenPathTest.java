package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;

class ConsumerRecordProcessorGoldenPathTest {

    @Test
    void shouldReturnSuccessWithStableStoreSequenceAndTraceEvent() {
        Fixture fixture = new Fixture();

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.received", "rm.consume.handle_success");
        }

        assertThat(result).isEqualTo(RecordProcessResult.SUCCESS);
        assertThat(fixture.observation.result).isEqualTo("success");
        InOrder sequence = inOrder(fixture.claimStore, fixture.businessInvoker, fixture.workStore);
        sequence.verify(fixture.claimStore).tryClaimConsumerMessageRecord(any(), any());
        sequence.verify(fixture.businessInvoker).invoke(fixture.listener, fixture.message);
        sequence.verify(fixture.claimStore).markConsumerMessageConsumed(anyString(), anyString());
        sequence.verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldUseAnnotatedObservationKindForAnnotatedListener() {
        Fixture fixture = new Fixture();
        ListenerDefinition definition = ListenerDefinition.forAnnotatedMethod("bean-record", "handle", String.class)
            .id("listener-annotated")
            .topic("topic-record")
            .group("group-record")
            .timeout(Duration.ofSeconds(5))
            .build();
        RegisteredListener annotatedListener = new RegisteredListener(definition, ignored -> {
        });

        RecordProcessResult result = fixture.processor.processRecord(annotatedListener, fixture.record);

        assertThat(result).isEqualTo(RecordProcessResult.SUCCESS);
        verify(fixture.businessInvoker).invoke(annotatedListener, fixture.message);
    }

    @ParameterizedTest
    @MethodSource("existingClaimResults")
    void shouldMapExistingClaimStateToStableResultAndTraceEvent(ConsumerMessageClaimResult claimResult,
            RecordProcessResult expectedResult, String expectedEvent, String expectedTraceResult) {
        Fixture fixture = new Fixture();
        when(fixture.claimStore.tryClaimConsumerMessageRecord(any(), any())).thenReturn(claimResult);

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains(expectedEvent);
            if (expectedTraceResult != null) {
                assertThat(events.results()).contains(expectedTraceResult);
            }
        }

        assertThat(result).isEqualTo(expectedResult);
        assertThat(fixture.observation.result).isEqualTo(expectedResult.observationResult());
        verify(fixture.businessInvoker, never()).invoke(any(), any());
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnConfirmPendingWhenConsumedConfirmationFails() {
        Fixture fixture = new Fixture();
        when(fixture.claimStore.markConsumerMessageConsumed(anyString(), anyString()))
            .thenThrow(new IllegalStateException("confirm down"));

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.confirm_fail");
        }

        assertThat(result).isEqualTo(RecordProcessResult.CONFIRM_PENDING);
        assertThat(fixture.observation.result).isEqualTo("confirm_pending");
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnClaimOwnerLostWhenConditionalConfirmationRejectsOwner() {
        Fixture fixture = new Fixture();
        when(fixture.claimStore.markConsumerMessageConsumed(anyString(), anyString())).thenReturn(false);

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.claim_owner_lost");
        }

        assertThat(result).isEqualTo(RecordProcessResult.CLAIM_OWNER_LOST);
        assertThat(fixture.observation.result).isEqualTo("claim_owner_lost");
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnDecodeFailWhenPayloadCannotBeDecoded() {
        Fixture fixture = new Fixture();
        when(fixture.digestGenerator.deserialize("payload", String.class))
            .thenThrow(new IllegalStateException("decode down"));

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.decode_fail");
        }

        assertThat(result).isEqualTo(RecordProcessResult.DECODE_FAIL);
        assertThat(fixture.observation.result).isEqualTo("decode_fail");
        verify(fixture.claimStore, never()).tryClaimConsumerMessageRecord(any(), any());
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnHandleFailWhenBusinessListenerFailsUnderBlockPolicy() {
        Fixture fixture = new Fixture();
        fixture.failBusinessInvocation();

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.handle_fail");
        }

        assertThat(result).isEqualTo(RecordProcessResult.HANDLE_FAIL);
        assertThat(fixture.observation.result).isEqualTo("handle_fail");
        verify(fixture.claimStore).markConsumerMessageFailed(anyString(), anyString());
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnRetryHandoffAfterAtomicRetryTransition() {
        Fixture fixture = new Fixture(ConsumerFailurePolicy.RETRY_THEN_BLOCK);
        fixture.failBusinessInvocation();
        when(fixture.retryHandoff.handoffConsumerMessageToRetry(any())).thenReturn(true);

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.retry_scheduled");
        }

        assertThat(result).isEqualTo(RecordProcessResult.RETRY_HANDOFF);
        assertThat(fixture.observation.result).isEqualTo("retry_handoff");
        InOrder sequence = inOrder(fixture.claimStore, fixture.retryHandoff, fixture.workStore);
        sequence.verify(fixture.claimStore).tryClaimConsumerMessageRecord(any(), any());
        sequence.verify(fixture.retryHandoff).handoffConsumerMessageToRetry(any());
        sequence.verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnParkedAfterParkRecordAndClaimArePersisted() {
        Fixture fixture = new Fixture(ConsumerFailurePolicy.PARK_AND_ADVANCE);
        fixture.failBusinessInvocation();
        ConsumerParkedRecord parkedRecord = mock(ConsumerParkedRecord.class);
        when(fixture.recordFactory.buildConsumerParkedRecord(any(), anyString(), anyString(), anyInt(), anyString(),
                anyLong(), anyString(), anyString(), anyString(), any(), any()))
            .thenReturn(parkedRecord);
        when(fixture.claimStore.parkConsumerMessageRecord(anyString(), anyString(), any())).thenReturn(true);

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.handle_fail", "rm.consume.parked");
        }

        assertThat(result).isEqualTo(RecordProcessResult.PARKED);
        assertThat(fixture.observation.result).isEqualTo("parked");
        InOrder sequence = inOrder(fixture.parkedStore, fixture.claimStore, fixture.workStore);
        sequence.verify(fixture.parkedStore).saveConsumerParkedRecord(parkedRecord);
        sequence.verify(fixture.claimStore).parkConsumerMessageRecord(anyString(), anyString(), any());
        sequence.verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    @Test
    void shouldReturnConsumeFailWhenClaimStoreFails() {
        Fixture fixture = new Fixture();
        when(fixture.claimStore.tryClaimConsumerMessageRecord(any(), any()))
            .thenThrow(new IllegalStateException("claim down"));

        RecordProcessResult result;
        try (TraceEvents events = new TraceEvents()) {
            result = fixture.process();
            assertThat(events.names()).contains("rm.consume.handle_fail");
        }

        assertThat(result).isEqualTo(RecordProcessResult.CONSUME_FAIL);
        assertThat(fixture.observation.result).isEqualTo("consume_fail");
        verify(fixture.businessInvoker, never()).invoke(any(), any());
        verify(fixture.workStore).saveConsumerWorkRecord(any());
    }

    private static Stream<Arguments> existingClaimResults() {
        return Stream.of(
                Arguments.of(ConsumerMessageClaimResult.ALREADY_CONSUMED, RecordProcessResult.DUPLICATE,
                        "rm.consume.duplicate", "消息已消费，忽略重复投递"),
                Arguments.of(ConsumerMessageClaimResult.ALREADY_PARKED, RecordProcessResult.PARKED_DUPLICATE,
                        "rm.consume.parked_duplicate", "消息已进入停车场，忽略重复投递"),
                Arguments.of(ConsumerMessageClaimResult.IN_PROGRESS, RecordProcessResult.IN_PROGRESS,
                        "rm.consume.in_progress", "消息仍在处理中，本次投递暂不放行提交"));
    }

    private static final class Fixture {

        private final ConsumerClaimStore claimStore = mock(ConsumerClaimStore.class);

        private final ConsumerParkedStore parkedStore = mock(ConsumerParkedStore.class);

        private final ConsumerWorkStore workStore = mock(ConsumerWorkStore.class);

        private final ConsumerRetryHandoff retryHandoff = mock(ConsumerRetryHandoff.class);

        private final ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);

        private final ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);

        private final BusinessMessageInvoker businessInvoker = mock(BusinessMessageInvoker.class);

        private final RecordingObservationHandle observation = new RecordingObservationHandle();

        private final ReliableMessage<String> message = ReliableMessage.of("topic-record", "TYPE", "DEFAULT", "KEY-1",
                "value");

        private final ConsumerMessageRecord claim = new ConsumerMessageRecord("claim-1", "digest-1", "message-1",
                "topic-record", 0, "group-record", 0L, "KEY-1", Instant.now());

        private final TransportMessageRecord record = new TransportMessageRecord("topic-record", 0, 0L, null, "payload",
                Map.of());

        private final RegisteredListener listener;

        private final ConsumerRecordProcessor processor;

        private Fixture() {
            this(ConsumerFailurePolicy.BLOCK);
        }

        private Fixture(ConsumerFailurePolicy failurePolicy) {
            message.setDigest("digest-1");
            ConsumerRetryOptions retryOptions = new ConsumerRetryOptions(3, Duration.ofSeconds(1), 2.0d,
                    Duration.ofSeconds(5));
            ListenerDefinition definition = ListenerDefinition.forHandler("handler-record", String.class)
                .id("listener-record")
                .topic("topic-record")
                .group("group-record")
                .timeout(Duration.ofSeconds(5))
                .failurePolicy(failurePolicy)
                .retryOptions(retryOptions)
                .build();
            listener = new RegisteredListener(definition, ignored -> {
            });
            ReliableMessageObservationCollector collector = new ReliableMessageObservationCollector() {
                @Override
                public ReliableMessageObservationHandle startConsume(ReliableMessageConsumeObservationContext context) {
                    return observation;
                }
            };
            processor = new ConsumerRecordProcessor(claimStore, parkedStore, workStore, retryHandoff, digestGenerator,
                    recordFactory, Duration.ofSeconds(5), collector, ReliableMessageTraceContextBridge.NO_OP,
                    businessInvoker, new ConsumerFailureDecisionEngine());
            when(digestGenerator.deserialize("payload", String.class)).thenReturn(message);
            when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
                .thenReturn(claim);
            when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(),
                    anyInt(), anyString(), anyString()))
                .thenReturn(mock(ConsumerWorkRecord.class));
            when(recordFactory.buildRawConsumerWorkRecord(anyString(), anyInt(), anyString(), anyLong(), any(),
                    anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(mock(ConsumerWorkRecord.class));
            when(claimStore.tryClaimConsumerMessageRecord(any(), any()))
                .thenReturn(ConsumerMessageClaimResult.ACQUIRED);
            when(claimStore.renewConsumerMessageClaim(anyString(), anyString(), any())).thenReturn(true);
            when(claimStore.markConsumerMessageConsumed(anyString(), anyString())).thenReturn(true);
        }

        private RecordProcessResult process() {
            return processor.processRecord(listener, record);
        }

        private void failBusinessInvocation() {
            doThrow(new ReliableMessageHandleException("business down", new IllegalStateException("boom"), false,
                    Map.of()))
                .when(businessInvoker)
                .invoke(listener, message);
        }

    }

    private static final class RecordingObservationHandle implements ReliableMessageObservationHandle {

        private String result;

        @Override
        public void enrichMessage(ReliableMessage<?> message) {
        }

        @Override
        public void stop(String result, String code, Throwable error) {
            this.result = result;
        }

    }

    private static final class TraceEvents implements AutoCloseable {

        private final Logger logger = (Logger) LoggerFactory.getLogger("org.dw.reliablemessage.trace");

        private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

        private TraceEvents() {
            appender.start();
            logger.addAppender(appender);
        }

        private List<String> names() {
            return appender.list.stream()
                .map(event -> event.getMDCPropertyMap().get(ReliableMessageTraceLogKeys.EVENT))
                .toList();
        }

        private List<String> results() {
            return appender.list.stream()
                .map(event -> event.getMDCPropertyMap().get(ReliableMessageTraceLogKeys.RESULT))
                .toList();
        }

        @Override
        public void close() {
            logger.detachAppender(appender);
            appender.stop();
        }

    }

}
