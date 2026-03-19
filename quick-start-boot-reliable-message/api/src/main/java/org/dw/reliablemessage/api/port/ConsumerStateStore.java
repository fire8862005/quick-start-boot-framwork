package org.dw.reliablemessage.api.port;

import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;

/**
 * 消费侧状态存储端口。
 */
public interface ConsumerStateStore {

    boolean isConsumed(String digest, String topic, String group);

    void saveConsumerMessageRecord(ConsumerMessageRecord record);

    void saveConsumerWorkRecord(ConsumerWorkRecord record);

    Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group);

    void saveOffset(ConsumerOffsetRecord record);
}
