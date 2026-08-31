package org.dw.reliablemessage.api.port;

import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;

/**
 * 消费执行流水存储端口。
 */
public interface ConsumerWorkStore {

    void saveConsumerWorkRecord(ConsumerWorkRecord record);

}
