package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;

/**
 * 应用侧重试任务存储端口。
 */
public interface ConsumerRetryStore {

    void saveConsumerRetryRecord(ConsumerRetryRecord record);

    List<ConsumerRetryRecord> findDueConsumerRetryRecords(Instant now, int limit);

    boolean tryAcquireConsumerRetry(String retryId, String owner, Instant now, Duration leaseTimeout);

    boolean renewConsumerRetry(String retryId, String owner, Instant now);

    boolean markConsumerRetryCompleted(String retryId, String owner, Instant completedAt);

    boolean rescheduleConsumerRetryRecord(ConsumerRetryRecord record, String owner);

    void releaseConsumerRetry(String retryId, String owner);

    void deleteConsumerRetryRecord(String retryId);

    boolean markConsumerRetryOrphaned(String retryId, String reason, Instant orphanedAt);

}
