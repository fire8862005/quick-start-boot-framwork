package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.junit.jupiter.api.Test;

class ConsumerRecordProcessorTest {

    @Test
    void shouldClassifyDecodeFailureWhenTransportHasNoOffset() {
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.deserialize("malformed", String.class)).thenThrow(new IllegalArgumentException("bad json"));
        ConsumerRecordProcessor processor = new ConsumerRecordProcessor(mock(ConsumerClaimStore.class),
                mock(ConsumerParkedStore.class), mock(ConsumerWorkStore.class), mock(ConsumerRetryHandoff.class),
                generator, mock(ReliableMessageRecordFactory.class), Duration.ofSeconds(5),
                ReliableMessageObservationCollector.NO_OP, ReliableMessageTraceContextBridge.NO_OP,
                mock(BusinessMessageInvoker.class), new ConsumerFailureDecisionEngine());
        RegisteredListener listener = new RegisteredListener(ListenerDefinition.forHandler("handler", String.class)
            .id("listener-no-offset")
            .topic("topic-record")
            .group("group-record")
            .build(), ignored -> {
            });

        RecordProcessResult result = processor.processRecord(listener,
                new TransportMessageRecord("topic-record", 0, null, "cursor-1", "malformed", Map.of()));

        assertThat(result).isEqualTo(RecordProcessResult.DECODE_FAIL);
    }

    @Test
    void shouldReturnDuplicateWithoutInvokingBusinessListener() {
        ConsumerClaimStore claimStore = mock(ConsumerClaimStore.class);
        ConsumerWorkStore workStore = mock(ConsumerWorkStore.class);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        BusinessMessageInvoker invoker = mock(BusinessMessageInvoker.class);
        ReliableMessage<String> message = ReliableMessage.of("topic-record", "TYPE", "DEFAULT", "KEY-1", "payload");
        message.setDigest("digest-record");
        ConsumerMessageRecord claim = new ConsumerMessageRecord("claim-record", "digest-record", "message-1",
                "topic-record", 0, "group-record", 0L, "KEY-1", Instant.now());
        when(digestGenerator.deserialize("raw-record", String.class)).thenReturn(message);
        when(recordFactory.buildConsumerMessageRecord(any(), anyString(), anyInt(), anyString(), anyLong()))
            .thenReturn(claim);
        when(claimStore.tryClaimConsumerMessageRecord(any(), any()))
            .thenReturn(ConsumerMessageClaimResult.ALREADY_CONSUMED);
        when(recordFactory.buildConsumerWorkRecord(any(), anyString(), anyInt(), anyString(), anyLong(), any(),
                anyInt(), anyString(), anyString()))
            .thenReturn(mock(ConsumerWorkRecord.class));
        ConsumerRecordProcessor processor = new ConsumerRecordProcessor(claimStore, mock(ConsumerParkedStore.class),
                workStore, mock(ConsumerRetryHandoff.class), digestGenerator, recordFactory, Duration.ofSeconds(5),
                ReliableMessageObservationCollector.NO_OP, ReliableMessageTraceContextBridge.NO_OP, invoker,
                new ConsumerFailureDecisionEngine());
        RegisteredListener listener = new RegisteredListener(ListenerDefinition.forHandler("handler", String.class)
            .id("listener-record")
            .topic("topic-record")
            .group("group-record")
            .timeout(Duration.ofSeconds(5))
            .build(), ignored -> {
            });

        RecordProcessResult result = processor.processRecord(listener,
                new TransportMessageRecord("topic-record", 0, 0L, null, "raw-record", Map.of()));

        assertThat(result).isEqualTo(RecordProcessResult.DUPLICATE);
        verify(invoker, never()).invoke(any(), any());
        verify(workStore).saveConsumerWorkRecord(any());
    }

}
