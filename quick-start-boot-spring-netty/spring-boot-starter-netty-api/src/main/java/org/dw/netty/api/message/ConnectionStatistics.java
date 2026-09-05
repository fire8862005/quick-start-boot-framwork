package org.dw.netty.api.message;

import java.util.List;

/**
 * 当前连接目录统计快照。
 */
public record ConnectionStatistics(String nodeId, int localConnectionCount, long localActiveConnectionCount,
        int totalConnectionCount, List<String> localConnectionIds, int totalNodeCount) {

    public ConnectionStatistics {
        localConnectionIds = List.copyOf(localConnectionIds);
    }

}
