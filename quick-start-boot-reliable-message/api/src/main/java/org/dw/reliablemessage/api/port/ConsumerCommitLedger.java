package org.dw.reliablemessage.api.port;

import java.time.Instant;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;

/**
 * 消费 ack/offset 提交账本端口。
 */
public interface ConsumerCommitLedger {

    void saveConsumerCommitRecord(ConsumerCommitRecord record);

    boolean markConsumerCommitAcked(String commitId, Instant ackedAt);

    boolean markConsumerCommitOffsetSaved(String commitId, Instant offsetSavedAt);

    Optional<ConsumerCommitRecord> findLatestAckedConsumerCommit(String topic, int partition, String group);

}
