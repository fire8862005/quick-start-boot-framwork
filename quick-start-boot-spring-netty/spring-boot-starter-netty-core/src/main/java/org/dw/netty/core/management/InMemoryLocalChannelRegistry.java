package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.Channel;

/**
 * 基于内存的本地连接注册表实现。
 */
public class InMemoryLocalChannelRegistry implements LocalChannelRegistry {

    /**
     * connectionId -> Channel 映射。
     */
    private final ConcurrentHashMap<String, Channel> connectionMap = new ConcurrentHashMap<>();

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        if (connectionId == null || channel == null) {
            return false;
        }
        connectionMap.put(connectionId, channel);
        return true;
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        return connectionMap.remove(connectionId) != null;
    }

    @Override
    public boolean exists(String connectionId) {
        return connectionId != null && connectionMap.containsKey(connectionId);
    }

    @Override
    public Channel getChannel(String connectionId) {
        return connectionMap.get(connectionId);
    }

    @Override
    public List<String> getConnectionIds() {
        return new ArrayList<>(connectionMap.keySet());
    }

    @Override
    public List<Channel> getChannels() {
        return new ArrayList<>(connectionMap.values());
    }

    @Override
    public int size() {
        return connectionMap.size();
    }

    @Override
    public long countActiveChannels() {
        return connectionMap.values().stream()
                .filter(Channel::isActive)
                .count();
    }
}
