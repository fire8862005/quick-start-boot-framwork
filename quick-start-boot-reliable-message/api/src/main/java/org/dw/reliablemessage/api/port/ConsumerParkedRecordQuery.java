package org.dw.reliablemessage.api.port;

import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;

/**
 * 停车场记录查询条件。
 */
public record ConsumerParkedRecordQuery(
        String digest,
        String listenerId,
        String groupId,
        ConsumerParkedStatus status,
        int limit
) {

    public ConsumerParkedRecordQuery {
        limit = limit <= 0 ? 20 : Math.min(limit, 100);
    }
}
