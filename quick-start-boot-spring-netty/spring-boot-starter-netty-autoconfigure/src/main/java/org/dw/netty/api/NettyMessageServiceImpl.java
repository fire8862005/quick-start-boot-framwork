package org.dw.netty.api;

import java.util.List;
import java.util.Map;

import org.dw.netty.management.ConnectionManager;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Service;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty消息服务实现类
 * 
 * @author praying
 * @date 2024/3/18 23:05
 * @description NettyMessageServiceImpl
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NettyMessageServiceImpl implements NettyMessageService {

    private final ConnectionManager connectionManager;

    @Override
    public void sendMessage(ChannelId channelId, Message message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        Channel channel = connectionManager.get(channelId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
            log.debug("发送消息到客户端: {} - {}", channelId, message.getMessageType());
        } else {
            log.warn("客户端连接不存在或已断开: {}", channelId);
        }
    }

    @Override
    public void sendMessage(ChannelId channelId, Object message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        Channel channel = connectionManager.get(channelId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
            log.debug("发送消息到客户端: {} - {}", channelId, message.getClass().getSimpleName());
        } else {
            log.warn("客户端连接不存在或已断开: {}", channelId);
        }
    }

    @Override
    public void sendMessage(Channel channel, Message message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
            log.debug("发送消息到客户端: {} - {}", channel.id(), message.getMessageType());
        } else {
            log.warn("客户端连接不存在或已断开: {}", channel != null ? channel.id() : "null");
        }
    }

    @Override
    public void sendMessage(Channel channel, Object message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
            log.debug("发送消息到客户端: {} - {}", channel.id(), message.getClass().getSimpleName());
        } else {
            log.warn("客户端连接不存在或已断开: {}", channel != null ? channel.id() : "null");
        }
    }

    @Override
    public void sendMessage(String connectionId, Message message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.send(connectionId, message);
        log.debug("发送消息到客户端: {} - {}", connectionId, message.getMessageType());
    }

    @Override
    public void sendMessage(String connectionId, Object message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.send(connectionId, message);
        log.debug("发送消息到客户端: {} - {}", connectionId, message.getClass().getSimpleName());
    }

    @Override
    public void broadcastMessage(Message message) {
        if (message == null) {
            log.warn("消息为空，忽略广播");
            return;
        }
        
        connectionManager.sendToAll(message);
        log.debug("广播消息: {} - {}", message.getMessageType(), message.getMessageId());
    }

    @Override
    public void broadcastMessage(Object message) {
        if (message == null) {
            log.warn("消息为空，忽略广播");
            return;
        }
        
        connectionManager.sendToAll(message);
        log.debug("广播消息: {}", message.getClass().getSimpleName());
    }

    @Override
    public void sendMessageToMultiple(List<ChannelId> channelIds, Message message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.sendToMultiple(channelIds, message);
        log.debug("向 {} 个客户端发送消息: {}", channelIds.size(), message.getMessageType());
    }

    @Override
    public void sendMessageToMultiple(List<ChannelId> channelIds, Object message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.sendToMultiple(channelIds, message);
        log.debug("向 {} 个客户端发送消息: {}", channelIds.size(), message.getClass().getSimpleName());
    }

    @Override
    public void sendMessageToMultipleByIds(List<String> connectionIds, Message message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.sendToMultipleByIds(connectionIds, message);
        log.debug("向 {} 个客户端发送消息: {}", connectionIds.size(), message.getMessageType());
    }

    @Override
    public void sendMessageToMultipleByIds(List<String> connectionIds, Object message) {
        if (message == null) {
            log.warn("消息为空，忽略发送");
            return;
        }
        
        connectionManager.sendToMultipleByIds(connectionIds, message);
        log.debug("向 {} 个客户端发送消息: {}", connectionIds.size(), message.getClass().getSimpleName());
    }

    @Override
    public int getActiveConnectionCount() {
        return connectionManager.getActiveConnections();
    }

    @Override
    public boolean isConnectionActive(ChannelId channelId) {
        return connectionManager.isActive(channelId);
    }

    @Override
    public boolean isConnectionActive(String connectionId) {
        return connectionManager.isActive(connectionId);
    }

    @Override
    public void closeConnection(ChannelId channelId) {
        connectionManager.close(channelId);
    }

    @Override
    public void closeConnection(String connectionId) {
        connectionManager.close(connectionId);
    }

    @Override
    public List<ChannelId> getAllChannelIds() {
        return connectionManager.getAllChannelIds();
    }

    @Override
    public List<String> getAllConnectionIds() {
        return connectionManager.getAllConnectionIds();
    }

    @Override
    public Map<String, Object> getConnectionStatistics() {
        return connectionManager.getStatistics();
    }
} 