package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单节点场景下的连接目录实现。
 */
public class LocalConnectionDirectory implements ConnectionDirectory {

    /**
     * 当前节点ID。
     */
    private final String currentNodeId;

    /**
     * connectionId -> nodeId 映射。
     */
    private final ConcurrentHashMap<String, String> connectionNodeMap = new ConcurrentHashMap<>();

    public LocalConnectionDirectory(String currentNodeId) {
        this.currentNodeId = currentNodeId;
    }

    @Override
    public boolean registerConnection(String connectionId, String nodeId, String remoteAddress) {
        if (connectionId == null) {
            return false;
        }
        String resolvedNodeId = nodeId == null || nodeId.isBlank() ? currentNodeId : nodeId;
        connectionNodeMap.put(connectionId, resolvedNodeId);
        return true;
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        return connectionNodeMap.remove(connectionId) != null;
    }

    @Override
    public boolean exists(String connectionId) {
        return connectionId != null && connectionNodeMap.containsKey(connectionId);
    }

    @Override
    public String getNodeId(String connectionId) {
        return connectionNodeMap.get(connectionId);
    }

    @Override
    public List<String> getAllConnectionIds() {
        return new ArrayList<>(connectionNodeMap.keySet());
    }

    @Override
    public List<String> getAllNodeIds() {
        List<String> nodeIds = new ArrayList<>();
        nodeIds.add(currentNodeId);
        return nodeIds;
    }

}
