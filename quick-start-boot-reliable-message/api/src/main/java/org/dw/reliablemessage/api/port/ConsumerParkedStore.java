package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;

/**
 * 消费停车场存储端口。
 */
public interface ConsumerParkedStore {

    void saveConsumerParkedRecord(ConsumerParkedRecord record);

    void deleteConsumerParkedRecord(String parkedId);

    Optional<ConsumerParkedRecord> findParkedRecord(String parkedId);

    List<ConsumerParkedRecord> findParkedRecords(ConsumerParkedRecordQuery query);

    boolean tryAcquireParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt,
            Duration replayLockTimeout);

    void releaseParkedReplay(String parkedId, String replayOwner);

    boolean renewParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt);

    boolean markParkedRecordReplayed(String parkedId, String replayOwner, Instant replayedAt);

    boolean completeParkedReplay(String parkedId, String claimId, String replayOwner, Instant replayedAt);

}
