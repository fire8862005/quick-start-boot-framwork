package org.dw.reliablemessage.core.consumer.commit;

import org.dw.reliablemessage.core.transport.TransportMessageRecord;

/**
 * transport 记录在分区内的位置。
 */
public record TransportRecordPosition(Long offset, String cursor) {

    public static TransportRecordPosition from(TransportMessageRecord record) {
        return new TransportRecordPosition(record.offset(), record.cursor());
    }

}
