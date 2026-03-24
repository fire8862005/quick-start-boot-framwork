package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费停车场记录。
 */
public record ConsumerParkedRecord(
        String id,
        String claimId,
        String digest,
        String messageId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String listenerId,
        String messageKey,
        String type,
        String subtype,
        String code,
        String result,
        String messageJson,
        String traceParent,
        String traceState,
        String replayOwner,
        Instant replayStartedAt,
        ConsumerParkedStatus status,
        Instant replayedAt,
        Instant createdAt
) {

    public ConsumerParkedRecord {
        status = status == null ? ConsumerParkedStatus.PARKED : status;
    }
}
