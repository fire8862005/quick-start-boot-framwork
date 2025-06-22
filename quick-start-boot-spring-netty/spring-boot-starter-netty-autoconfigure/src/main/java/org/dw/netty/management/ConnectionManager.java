package org.dw.netty.management;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接管理器，管理所有客户端连接
 * 
 * @author praying
 * @date 2024/3/17 22:58
 * @description ConnectionManager
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConnectionManager {

    private final ConcurrentHashMap<ChannelId, Channel> channels = new ConcurrentHashMap<>();
    private final ConnectionIdManager connectionIdManager;

    /**
     * 添加连接
     * 
     * @param channel 通道对象
     */
    public void add(Channel channel) {
        channels.put(channel.id(), channel);
        log.info("Channel connected: {}, total connections: {}", channel.id(), channels.size());
    }

    /**
     * 添加连接并注册业务标识符
     * 
     * @param channel 通道对象
     * @param connectionId 业务标识符
     */
    public void add(Channel channel, String connectionId) {
        add(channel);
        connectionIdManager.registerConnectionId(channel, connectionId);
    }

    /**
     * 移除连接
     * 
     * @param channel 通道对象
     */
    public void remove(Channel channel) {
        channels.remove(channel.id());
        connectionIdManager.removeConnectionId(channel);
        log.info("Channel disconnected: {}, total connections: {}", channel.id(), channels.size());
    }

    /**
     * 根据ChannelId获取通道
     * 
     * @param channelId 通道ID
     * @return 通道对象
     */
    public Channel get(ChannelId channelId) {
        return channels.get(channelId);
    }

    /**
     * 根据业务标识符获取通道
     * 
     * @param connectionId 业务标识符
     * @return 通道对象
     */
    public Channel get(String connectionId) {
        ChannelId channelId = connectionIdManager.getChannelId(connectionId);
        return channelId != null ? channels.get(channelId) : null;
    }

    /**
     * 向指定通道发送消息
     * 
     * @param channelId 通道ID
     * @param message 消息对象
     */
    public void send(ChannelId channelId, Object message) {
        Channel channel = get(channelId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
        } else {
            log.warn("Cannot send message, channel not found or inactive: {}", channelId);
        }
    }

    /**
     * 向指定通道发送消息（通过业务标识符）
     * 
     * @param connectionId 业务标识符
     * @param message 消息对象
     */
    public void send(String connectionId, Object message) {
        Channel channel = get(connectionId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
        } else {
            log.warn("Cannot send message, connection not found or inactive: {}", connectionId);
        }
    }

    /**
     * 向所有活跃连接发送消息
     * 
     * @param message 消息对象
     */
    public void sendToAll(Object message) {
        channels.values().forEach(channel -> {
            if (channel.isActive()) {
                channel.writeAndFlush(message);
            }
        });
    }

    /**
     * 向多个指定连接发送消息
     * 
     * @param channelIds 通道ID列表
     * @param message 消息对象
     */
    public void sendToMultiple(List<ChannelId> channelIds, Object message) {
        channelIds.forEach(channelId -> send(channelId, message));
    }

    /**
     * 向多个指定连接发送消息（通过业务标识符）
     * 
     * @param connectionIds 业务标识符列表
     * @param message 消息对象
     */
    public void sendToMultipleByIds(List<String> connectionIds, Object message) {
        connectionIds.forEach(connectionId -> send(connectionId, message));
    }

    /**
     * 获取活跃连接数
     * 
     * @return 活跃连接数
     */
    public int getActiveConnections() {
        return channels.size();
    }

    /**
     * 检查连接是否活跃（通过ChannelId）
     * 
     * @param channelId 通道ID
     * @return 是否活跃
     */
    public boolean isActive(ChannelId channelId) {
        Channel channel = get(channelId);
        return channel != null && channel.isActive();
    }

    /**
     * 检查连接是否活跃（通过业务标识符）
     * 
     * @param connectionId 业务标识符
     * @return 是否活跃
     */
    public boolean isActive(String connectionId) {
        Channel channel = get(connectionId);
        return channel != null && channel.isActive();
    }

    /**
     * 关闭连接（通过ChannelId）
     * 
     * @param channelId 通道ID
     */
    public void close(ChannelId channelId) {
        Channel channel = get(channelId);
        if (channel != null) {
            channel.close();
            log.info("Close connection: {}", channelId);
        }
    }

    /**
     * 关闭连接（通过业务标识符）
     * 
     * @param connectionId 业务标识符
     */
    public void close(String connectionId) {
        Channel channel = get(connectionId);
        if (channel != null) {
            channel.close();
            log.info("Close connection: {}", connectionId);
        }
    }

    /**
     * 获取所有ChannelId
     * 
     * @return ChannelId列表
     */
    public List<ChannelId> getAllChannelIds() {
        return connectionIdManager.getAllChannelIds();
    }

    /**
     * 获取所有业务标识符
     * 
     * @return 业务标识符列表
     */
    public List<String> getAllConnectionIds() {
        return connectionIdManager.getAllConnectionIds();
    }

    /**
     * 获取连接统计信息
     * 
     * @return 统计信息
     */
    public java.util.Map<String, Object> getStatistics() {
        java.util.Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("totalConnections", channels.size());
        stats.put("activeConnections", getActiveConnections());
        stats.put("channelIds", getAllChannelIds().stream()
                .map(ChannelId::asShortText)
                .collect(Collectors.toList()));
        stats.put("connectionIds", getAllConnectionIds());
        stats.put("connectionIdStats", connectionIdManager.getStatistics());
        return stats;
    }
} 