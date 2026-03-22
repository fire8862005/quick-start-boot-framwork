package org.dw.reliablemessage.core.compensation;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.junit.jupiter.api.Test;

/**
 * 补偿服务测试。
 */
class ReliableMessageCompensationServiceTest {

    @Test
    void shouldSkipDispatchingRecordWhenScanningCandidates() {
        ProducerLogStore producerLogStore = mock(ProducerLogStore.class);
        DistributedExecutionLock executionLock = mock(DistributedExecutionLock.class);
        ReliableMessageDispatcher dispatcher = mock(ReliableMessageDispatcher.class);
        ReliableMessageRecordFactory recordFactory = mock(ReliableMessageRecordFactory.class);
        when(executionLock.tryLock(anyString(), anyLong(), anyLong())).thenReturn(true);
        when(producerLogStore.findCompensationCandidates(20)).thenReturn(List.of(new ProcessingMessageRecord(
                "digest-1",
                "message-1",
                0,
                "message-1",
                "topic-a",
                null,
                null,
                "TYPE",
                "SUBTYPE",
                "KEY",
                0,
                false,
                ReliableMessageStatus.READY,
                ProcessingMessageRecord.STATE_DISPATCHING,
                "{\"topic\":\"topic-a\"}",
                null,
                null,
                Instant.now(),
                Instant.now().minusSeconds(3)
        )));

        ReliableMessageCompensationService service = new ReliableMessageCompensationService(
                producerLogStore,
                executionLock,
                dispatcher,
                recordFactory,
                "lock-a",
                Duration.ofSeconds(5),
                Duration.ofSeconds(1),
                1,
                20,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                ReliableMessageObservationCollector.NO_OP,
                ReliableMessageTraceContextBridge.NO_OP
        );

        service.scanAndCompensate();

        verify(producerLogStore, never()).updateProcessingRecord(org.mockito.ArgumentMatchers.any());
        verify(producerLogStore, never()).saveDeadRecord(org.mockito.ArgumentMatchers.any());
        verify(producerLogStore, never()).deleteProcessingRecord(anyString());
        verifyNoInteractions(dispatcher);
        verify(executionLock).unlock("lock-a");
    }
}
