package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;

/**
 * 消费 claim 状态迁移端口。
 */
public interface ConsumerClaimStore {

    /**
     * 原子抢占消费 claim。
     */
    ConsumerMessageClaimResult tryClaimConsumerMessageRecord(ConsumerMessageRecord record, Duration processingTimeout);

    void saveConsumerMessageRecord(ConsumerMessageRecord record);

    void markConsumerMessageConsumed(String id);

    boolean markConsumerMessageConsumed(String id, String claimOwner);

    void markConsumerMessageFailed(String id);

    boolean markConsumerMessageFailed(String id, String claimOwner);

    boolean renewConsumerMessageClaim(String id, String claimOwner, Instant renewedAt);

    boolean markConsumerMessageRetryWaiting(String id, String claimOwner, Instant waitingAt);

    boolean isConsumerMessageRetryWaiting(String id);

    boolean isConsumerMessageRetryExhausted(String id);

    boolean markConsumerMessageConsumedAfterRetry(String id, Instant completedAt);

    boolean markConsumerMessageFailedAfterRetry(String id, Instant failedAt);

    boolean parkConsumerMessageRecordAfterRetry(String id, ConsumerMessageRecord record, Instant parkedAt);

    void parkConsumerMessageRecord(ConsumerMessageRecord record);

    boolean parkConsumerMessageRecord(String id, String claimOwner, ConsumerMessageRecord record);

    void deleteConsumerMessageRecord(String id);

}
