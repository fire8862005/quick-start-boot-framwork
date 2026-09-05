package org.dw.netty.api.message;

import java.util.List;

/**
 * 广播投递结果。远端计数表示节点 adapter 已接受，不代表每个远端客户端已收到。
 */
public record BroadcastResult(int localAttemptedCount, int localSucceededCount, int remoteNodeAttemptedCount,
        int remoteNodeAcceptedCount, List<SendResult> failures) {

    public BroadcastResult {
        failures = List.copyOf(failures);
    }

    public boolean successful() {
        return failures.isEmpty();
    }

}
