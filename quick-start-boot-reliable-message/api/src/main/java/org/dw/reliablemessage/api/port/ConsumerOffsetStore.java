package org.dw.reliablemessage.api.port;

import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;

/**
 * 消费 offset 存储端口。
 */
public interface ConsumerOffsetStore {

    Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group);

    void saveOffset(ConsumerOffsetRecord record);

}
