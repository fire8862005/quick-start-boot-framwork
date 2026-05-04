package org.dw.reliablemessage.api.store.model;

import java.time.Instant;
import java.util.Map;

/**
 * 消费失败应用侧重试任务。
 */
public record ConsumerRetryRecord(
        String id,
        String claimId,
        String listenerId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String messageKey,
        String digest,
        String messageId,
        String payload,
        Map<String, String> headers,
        int attempt,
        int maxAttempts,
        Instant nextRetryAt,
        String lastFailureCode,
        String lastFailureReason,
        ConsumerRetryState state,
        String claimOwner,
        Instant claimOwnerUpdatedAt,
        Instant createdAt,
        Instant updatedAt
) {

    public ConsumerRetryRecord {
        headers = headers == null ? Map.of() : Map.copyOf(headers);
        state = state == null ? ConsumerRetryState.WAITING : state;
        claimOwner = claimOwner == null ? "" : claimOwner;
    }
}
