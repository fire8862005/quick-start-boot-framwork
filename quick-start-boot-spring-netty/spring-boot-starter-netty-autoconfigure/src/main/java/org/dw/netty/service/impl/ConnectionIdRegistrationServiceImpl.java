package org.dw.netty.service.impl;

import java.util.List;
import java.util.Map;

import org.dw.netty.management.ConnectionIdManager;
import org.dw.netty.management.ConnectionManager;
import org.dw.netty.service.ConnectionIdRegistrationService;
import org.springframework.stereotype.Service;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接标识符注册服务实现
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ConnectionIdRegistrationServiceImpl
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConnectionIdRegistrationServiceImpl implements ConnectionIdRegistrationService {
    
    private final ConnectionIdManager connectionIdManager;
    private final ConnectionManager connectionManager;
    
    @Override
    public boolean registerConnectionId(Channel channel, String connectionId) {
        if (channel == null || connectionId == null || connectionId.trim().isEmpty()) {
            log.warn("注册业务标识符失败：参数为空");
            return false;
        }
        
        try {
            connectionIdManager.registerConnectionId(channel, connectionId);
            log.info("注册业务标识符成功: {} -> {}", connectionId, channel.id());
            return true;
        } catch (Exception e) {
            log.error("注册业务标识符失败: {}", e.getMessage(), e);
            return false;
        }
    }
    
    @Override
    public boolean registerConnectionId(ChannelId channelId, String connectionId) {
        if (channelId == null || connectionId == null || connectionId.trim().isEmpty()) {
            log.warn("注册业务标识符失败：参数为空");
            return false;
        }
        
        Channel channel = connectionManager.get(channelId);
        if (channel == null) {
            log.warn("注册业务标识符失败：通道不存在: {}", channelId);
            return false;
        }
        
        return registerConnectionId(channel, connectionId);
    }
    
    @Override
    public boolean updateConnectionId(String oldConnectionId, String newConnectionId) {
        if (oldConnectionId == null || newConnectionId == null || 
            oldConnectionId.trim().isEmpty() || newConnectionId.trim().isEmpty()) {
            log.warn("更新业务标识符失败：参数为空");
            return false;
        }
        
        if (oldConnectionId.equals(newConnectionId)) {
            log.warn("更新业务标识符失败：新旧标识符相同");
            return false;
        }
        
        try {
            // 获取旧的ChannelId
            ChannelId channelId = connectionIdManager.getChannelId(oldConnectionId);
            if (channelId == null) {
                log.warn("更新业务标识符失败：旧标识符不存在: {}", oldConnectionId);
                return false;
            }
            
            // 移除旧的映射
            connectionIdManager.removeConnectionId(oldConnectionId);
            
            // 建立新的映射
            Channel channel = connectionManager.get(channelId);
            if (channel != null) {
                connectionIdManager.registerConnectionId(channel, newConnectionId);
                log.info("更新业务标识符成功: {} -> {}", oldConnectionId, newConnectionId);
                return true;
            } else {
                log.warn("更新业务标识符失败：通道不存在: {}", channelId);
                return false;
            }
        } catch (Exception e) {
            log.error("更新业务标识符失败: {}", e.getMessage(), e);
            return false;
        }
    }
    
    @Override
    public boolean removeConnectionId(String connectionId) {
        if (connectionId == null || connectionId.trim().isEmpty()) {
            log.warn("移除业务标识符失败：参数为空");
            return false;
        }
        
        try {
            connectionIdManager.removeConnectionId(connectionId);
            log.info("移除业务标识符成功: {}", connectionId);
            return true;
        } catch (Exception e) {
            log.error("移除业务标识符失败: {}", e.getMessage(), e);
            return false;
        }
    }
    
    @Override
    public boolean removeConnectionId(ChannelId channelId) {
        if (channelId == null) {
            log.warn("移除业务标识符失败：参数为空");
            return false;
        }
        
        try {
            connectionIdManager.removeConnectionId(channelId);
            log.info("移除业务标识符成功: {}", channelId);
            return true;
        } catch (Exception e) {
            log.error("移除业务标识符失败: {}", e.getMessage(), e);
            return false;
        }
    }
    
    @Override
    public String getConnectionId(ChannelId channelId) {
        return connectionIdManager.getConnectionId(channelId);
    }
    
    @Override
    public ChannelId getChannelId(String connectionId) {
        return connectionIdManager.getChannelId(connectionId);
    }
    
    @Override
    public boolean hasConnectionId(String connectionId) {
        return connectionIdManager.hasConnectionId(connectionId);
    }
    
    @Override
    public boolean hasChannelId(ChannelId channelId) {
        return connectionIdManager.hasChannelId(channelId);
    }
    
    @Override
    public List<String> getAllConnectionIds() {
        return connectionIdManager.getAllConnectionIds();
    }
    
    @Override
    public List<ChannelId> getAllChannelIds() {
        return connectionIdManager.getAllChannelIds();
    }
    
    @Override
    public Map<String, Object> getStatistics() {
        return connectionIdManager.getStatistics();
    }
} 