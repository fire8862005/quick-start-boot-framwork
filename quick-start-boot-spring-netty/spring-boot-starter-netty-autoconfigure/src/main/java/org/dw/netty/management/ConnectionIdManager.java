package org.dw.netty.management;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接标识符管理器，管理ChannelId和业务标识符之间的映射关系
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ConnectionIdManager
 */
@Slf4j
@Component
public class ConnectionIdManager {
    
    /**
     * ChannelId -> 业务标识符的映射
     */
    private final ConcurrentHashMap<ChannelId, String> channelToConnectionId = new ConcurrentHashMap<>();
    
    /**
     * 业务标识符 -> ChannelId的映射
     */
    private final ConcurrentHashMap<String, ChannelId> connectionIdToChannel = new ConcurrentHashMap<>();
    
    /**
     * 注册连接标识符
     * 
     * @param channel 通道对象
     * @param connectionId 业务标识符
     */
    public void registerConnectionId(Channel channel, String connectionId) {
        if (channel == null || connectionId == null || connectionId.trim().isEmpty()) {
            log.warn("注册连接标识符失败：channel或connectionId为空");
            return;
        }
        
        ChannelId channelId = channel.id();
        
        // 如果业务标识符已存在，先移除旧的映射
        ChannelId oldChannelId = connectionIdToChannel.get(connectionId);
        if (oldChannelId != null && !oldChannelId.equals(channelId)) {
            channelToConnectionId.remove(oldChannelId);
            log.info("移除旧的连接映射: {} -> {}", connectionId, oldChannelId);
        }
        
        // 建立新的映射关系
        channelToConnectionId.put(channelId, connectionId);
        connectionIdToChannel.put(connectionId, channelId);
        
        log.info("注册连接标识符: {} -> {}", connectionId, channelId);
    }
    
    /**
     * 根据ChannelId获取业务标识符
     * 
     * @param channelId 通道ID
     * @return 业务标识符
     */
    public String getConnectionId(ChannelId channelId) {
        return channelToConnectionId.get(channelId);
    }
    
    /**
     * 根据业务标识符获取ChannelId
     * 
     * @param connectionId 业务标识符
     * @return 通道ID
     */
    public ChannelId getChannelId(String connectionId) {
        return connectionIdToChannel.get(connectionId);
    }
    
    /**
     * 移除连接标识符映射
     * 
     * @param channel 通道对象
     */
    public void removeConnectionId(Channel channel) {
        if (channel == null) {
            return;
        }
        
        ChannelId channelId = channel.id();
        String connectionId = channelToConnectionId.remove(channelId);
        
        if (connectionId != null) {
            connectionIdToChannel.remove(connectionId);
            log.info("移除连接标识符映射: {} -> {}", connectionId, channelId);
        }
    }
    
    /**
     * 根据业务标识符移除连接
     * 
     * @param connectionId 业务标识符
     */
    public void removeConnectionId(String connectionId) {
        ChannelId channelId = connectionIdToChannel.remove(connectionId);
        if (channelId != null) {
            channelToConnectionId.remove(channelId);
            log.info("移除连接标识符映射: {} -> {}", connectionId, channelId);
        }
    }
    
    /**
     * 根据ChannelId移除连接
     * 
     * @param channelId 通道ID
     */
    public void removeConnectionId(ChannelId channelId) {
        if (channelId == null) {
            return;
        }
        
        String connectionId = channelToConnectionId.remove(channelId);
        if (connectionId != null) {
            connectionIdToChannel.remove(connectionId);
            log.info("移除连接标识符映射: {} -> {}", connectionId, channelId);
        }
    }
    
    /**
     * 检查业务标识符是否存在
     * 
     * @param connectionId 业务标识符
     * @return 是否存在
     */
    public boolean hasConnectionId(String connectionId) {
        return connectionIdToChannel.containsKey(connectionId);
    }
    
    /**
     * 检查ChannelId是否存在
     * 
     * @param channelId 通道ID
     * @return 是否存在
     */
    public boolean hasChannelId(ChannelId channelId) {
        return channelToConnectionId.containsKey(channelId);
    }
    
    /**
     * 获取所有业务标识符
     * 
     * @return 业务标识符列表
     */
    public List<String> getAllConnectionIds() {
        return connectionIdToChannel.keySet().stream().collect(Collectors.toList());
    }
    
    /**
     * 获取所有ChannelId
     * 
     * @return ChannelId列表
     */
    public List<ChannelId> getAllChannelIds() {
        return channelToConnectionId.keySet().stream().collect(Collectors.toList());
    }
    
    /**
     * 获取连接统计信息
     * 
     * @return 统计信息
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new ConcurrentHashMap<>();
        stats.put("totalConnections", channelToConnectionId.size());
        stats.put("connectionIds", getAllConnectionIds());
        stats.put("channelIds", getAllChannelIds().stream()
                .map(ChannelId::asShortText)
                .collect(Collectors.toList()));
        return stats;
    }
    
    /**
     * 清空所有映射关系
     */
    public void clear() {
        channelToConnectionId.clear();
        connectionIdToChannel.clear();
        log.info("清空所有连接标识符映射");
    }
} 