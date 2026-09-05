package org.dw.netty.api.message;

import java.util.List;

/**
 * 批量消息投递结果，结果顺序与输入目标顺序一致。
 */
public record BatchSendResult(List<SendResult> results) {

    public BatchSendResult {
        results = List.copyOf(results);
    }

    public int attemptedCount() {
        return results.size();
    }

    public long succeededCount() {
        return results.stream().filter(SendResult::successful).count();
    }

}
