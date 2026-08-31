package org.dw.reliablemessage.api.port;

import java.time.Instant;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;

/**
 * 消费阻断记录存储端口。
 */
public interface ConsumerBlockStore {

    void saveConsumerBlockRecord(ConsumerBlockRecord record);

    Optional<ConsumerBlockRecord> findBlockingConsumerBlockRecord(String listenerId, String groupId, String topic,
            Integer partition);

    void deleteConsumerBlockRecord(String blockId);

    boolean markConsumerBlockRetryExhausted(String blockId, Instant exhaustedAt);

}
