package org.dw.reliablemessage.core.consumer;

import java.time.Instant;

/**
 * listener 最近一次阻断位置快照。
 */
public record ListenerBlockedSnapshot(String code, String topic, Integer partition, Long offset, String digest,
        Instant happenedAt) {
}
