package org.dw.reliablemessage.core.transport;

import java.util.List;

/**
 * 传输层批量消息。
 *
 * @param records        批次消息
 * @param acknowledgment 批量确认句柄
 */
public record TransportMessageBatch(
        List<TransportMessageRecord> records,
        TransportAcknowledgment acknowledgment
) {
}
