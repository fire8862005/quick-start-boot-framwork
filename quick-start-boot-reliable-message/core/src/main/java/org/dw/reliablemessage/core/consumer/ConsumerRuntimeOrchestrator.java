package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;

import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerIdempotencyStore;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;

/**
 * 消费运行时门面，只负责组件装配和对外能力转发。
 */
public class ConsumerRuntimeOrchestrator {

    private final ConsumerRecordProcessor recordProcessor;

    private final ConsumerRetryProcessor retryProcessor;

    private final ContiguousAckCoordinator ackCoordinator;

    private final ConsumerLifecycleManager lifecycleManager;

    public ConsumerRuntimeOrchestrator(MessageTransportConsumerBinder consumerBinder,
            ConsumerClaimStore consumerClaimStore, ConsumerRetryStore consumerRetryStore,
            ConsumerParkedStore consumerParkedStore, ConsumerBlockStore consumerBlockStore,
            ConsumerCommitLedger consumerCommitLedger, ConsumerOffsetStore consumerOffsetStore,
            ConsumerIdempotencyStore consumerIdempotencyStore, ConsumerWorkStore consumerWorkStore,
            ConsumerRetryHandoff consumerRetryHandoff, ReliableMessageDigestGenerator digestGenerator,
            ReliableMessageRecordFactory recordFactory, ExecutorService businessExecutor, Duration defaultTimeout,
            Duration pollTimeout, int batchCommitSize, ReliableMessageObservationCollector observationCollector,
            ReliableMessageTraceContextBridge traceContextBridge) {
        ReliableMessageObservationCollector collector = observationCollector == null
                ? ReliableMessageObservationCollector.NO_OP : observationCollector;
        ReliableMessageTraceContextBridge contextBridge = traceContextBridge == null
                ? ReliableMessageTraceContextBridge.NO_OP : traceContextBridge;
        int effectiveBatchSize = batchCommitSize <= 0 ? 1 : batchCommitSize;
        long pollTimeoutMillis = pollTimeout.toMillis();
        BusinessMessageInvoker businessMessageInvoker = new DefaultBusinessMessageInvoker();
        ConsumerFailureDecisionEngine failureDecisionEngine = new ConsumerFailureDecisionEngine();
        boolean consumerInfrastructureAvailable = consumerClaimStore != null && consumerRetryStore != null
                && consumerParkedStore != null && consumerBlockStore != null && consumerCommitLedger != null
                && consumerOffsetStore != null && consumerIdempotencyStore != null && consumerWorkStore != null
                && consumerRetryHandoff != null;

        this.lifecycleManager = new ConsumerLifecycleManager(consumerBinder, consumerCommitLedger, consumerOffsetStore,
                consumerInfrastructureAvailable, recordFactory, defaultTimeout, pollTimeoutMillis);
        this.recordProcessor = new ConsumerRecordProcessor(consumerClaimStore, consumerParkedStore, consumerWorkStore,
                consumerRetryHandoff, digestGenerator, recordFactory, defaultTimeout, collector, contextBridge,
                businessMessageInvoker, failureDecisionEngine);
        this.retryProcessor = new ConsumerRetryProcessor(consumerClaimStore, consumerRetryStore, consumerParkedStore,
                consumerBlockStore, digestGenerator, recordFactory, businessMessageInvoker, failureDecisionEngine,
                defaultTimeout, effectiveBatchSize, lifecycleManager.registeredListeners());
        this.ackCoordinator = new ContiguousAckCoordinator(consumerBlockStore, consumerCommitLedger,
                consumerOffsetStore, recordFactory, businessExecutor, pollTimeoutMillis, effectiveBatchSize,
                contextBridge, recordProcessor, lifecycleManager);
        this.lifecycleManager.configure(ackCoordinator::handleBatch, retryProcessor);
    }

    public void start(ListenerRegistry registry) {
        lifecycleManager.start(registry);
    }

    public void stop() {
        lifecycleManager.stop();
    }

    public boolean isRunning() {
        return lifecycleManager.isRunning();
    }

    public int getInFlightTaskCount() {
        return lifecycleManager.getInFlightTaskCount();
    }

    public ConsumerControlResult pauseListener(String listenerId) {
        return lifecycleManager.pauseListener(listenerId);
    }

    public ConsumerControlResult resumeListener(String listenerId) {
        return lifecycleManager.resumeListener(listenerId);
    }

    public List<ListenerRuntimeSnapshot> listenerSnapshots() {
        return lifecycleManager.listenerSnapshots();
    }

    public int getBlockedListenerCount() {
        return lifecycleManager.getBlockedListenerCount();
    }

    public int getBlockedPartitionCount() {
        return lifecycleManager.getBlockedPartitionCount();
    }

}
