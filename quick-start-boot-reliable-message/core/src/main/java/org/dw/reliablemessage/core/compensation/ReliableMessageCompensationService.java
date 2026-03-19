package org.dw.reliablemessage.core.compensation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.dw.reliablemessage.api.model.ReliableMessageSendResult;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.api.port.ProducerLogStore;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.gateway.ReliableMessageDispatcher;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;

/**
 * 补偿服务。
 */
public class ReliableMessageCompensationService {

    private final ProducerLogStore producerLogStore;
    private final DistributedExecutionLock executionLock;
    private final ReliableMessageDispatcher dispatcher;
    private final ReliableMessageRecordFactory recordFactory;
    private final String lockName;
    private final Duration readyResendDelay;
    private final Duration deadAfter;
    private final int maxRetryTimes;
    private final int batchSize;
    private final Duration waitTimeout;
    private final Duration leaseTimeout;

    public ReliableMessageCompensationService(ProducerLogStore producerLogStore,
                                              DistributedExecutionLock executionLock,
                                              ReliableMessageDispatcher dispatcher,
                                              ReliableMessageRecordFactory recordFactory,
                                              String lockName,
                                              Duration readyResendDelay,
                                              Duration deadAfter,
                                              int maxRetryTimes,
                                              int batchSize,
                                              Duration waitTimeout,
                                              Duration leaseTimeout) {
        this.producerLogStore = producerLogStore;
        this.executionLock = executionLock;
        this.dispatcher = dispatcher;
        this.recordFactory = recordFactory;
        this.lockName = lockName;
        this.readyResendDelay = readyResendDelay;
        this.deadAfter = deadAfter;
        this.maxRetryTimes = maxRetryTimes;
        this.batchSize = batchSize;
        this.waitTimeout = waitTimeout;
        this.leaseTimeout = leaseTimeout;
    }

    public void scanAndCompensate() {
        boolean locked = executionLock.tryLock(lockName, waitTimeout.toMillis(), leaseTimeout.toMillis());
        if (!locked) {
            return;
        }
        try {
            List<ProcessingMessageRecord> candidates = producerLogStore.findCompensationCandidates(batchSize);
            for (ProcessingMessageRecord candidate : candidates) {
                handle(candidate);
            }
        } finally {
            executionLock.unlock(lockName);
        }
    }

    private void handle(ProcessingMessageRecord record) {
        // 首发或重发刚进入发送态时，不能让补偿线程提前接管；超过宽限窗口则按异常中断恢复。
        if (shouldSkipDispatchingRecord(record)) {
            return;
        }
        if (shouldMarkDead(record)) {
            moveToDead(record);
            return;
        }
        if (!shouldRetry(record)) {
            return;
        }
        ProcessingMessageRecord retryRecord = record.withRetryStatus(record.retryTimes() == null ? 1 : record.retryTimes() + 1);
        producerLogStore.updateProcessingRecord(retryRecord);
        dispatcher.resend(retryRecord).thenAccept(result -> handleResendResult(retryRecord, result));
    }

    private void handleResendResult(ProcessingMessageRecord record, ReliableMessageSendResult sendResult) {
        if (!sendResult.success()) {
            producerLogStore.findProcessingRecord(record.id()).ifPresent(existing -> producerLogStore.updateProcessingRecord(existing.markFailed()));
        }
    }

    private boolean shouldSkipDispatchingRecord(ProcessingMessageRecord record) {
        if (!record.isDispatching()) {
            return false;
        }
        return Duration.between(record.updatedAt(), Instant.now()).compareTo(readyResendDelay) < 0;
    }

    private boolean shouldRetry(ProcessingMessageRecord record) {
        if (record.status() == ReliableMessageStatus.FAIL) {
            return true;
        }
        if (record.status() == ReliableMessageStatus.READY) {
            return Duration.between(record.createdAt(), Instant.now()).compareTo(readyResendDelay) >= 0;
        }
        return false;
    }

    private boolean shouldMarkDead(ProcessingMessageRecord record) {
        Duration age = Duration.between(record.createdAt(), Instant.now());
        if (record.status() == ReliableMessageStatus.READY) {
            return age.compareTo(deadAfter) >= 0;
        }
        if (record.status() == ReliableMessageStatus.FAIL || record.status() == ReliableMessageStatus.COMPENSATE) {
            int retryTimes = record.retryTimes() == null ? 0 : record.retryTimes();
            return retryTimes > maxRetryTimes || age.compareTo(deadAfter) >= 0;
        }
        return record.status() == ReliableMessageStatus.DEAD;
    }

    private void moveToDead(ProcessingMessageRecord record) {
        ProcessingMessageRecord deadRecord = record.markDead();
        producerLogStore.updateProcessingRecord(deadRecord);
        producerLogStore.saveDeadRecord(recordFactory.buildDeadRecord(deadRecord));
        producerLogStore.deleteProcessingRecord(deadRecord.id());
    }
}
