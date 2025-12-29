package org.dw.netty.api.message;

import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;
import org.dw.netty.core.management.DistributedConnectionManager;
import org.springframework.stereotype.Service;

import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty消息服务实现类
 * <p>
 * 实现消息发送和连接管理功能，负责消息的发送、广播和连接状态查询等操作。
 * 该实现依赖ConnectionManager进行底层的连接管理和消息传输。
 *
 * @author praying
 * @date 2024/06/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DefaultNettyMessageService implements NettyMessageService {

    private final DistributedConnectionManager connectionManager;

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        return connectionManager.registerConnection(connectionId, channel);
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        return connectionManager.unregisterConnection(connectionId);
    }

    @Override
    public void sendMessage(String connectionId, Message message) {
        try {
            connectionManager.sendMessage(connectionId, message);
        } catch (Exception e) {
            log.error("发送消息失败: connectionId={}, messageId={}",
                    connectionId, message.getId(), e);
        }
    }

    @Override
    public void sendMessageToMultipleByIds(List<String> connectionIds, Message message) {
        try {
            connectionManager.sendToMultipleByIds(connectionIds, message);
        } catch (Exception e) {
            log.error("批量发送消息失败: connections={}, messageId={}",
                    connectionIds.size(), message.getId(), e);
        }
    }

    @Override
    public void broadcastMessage(Message message) {
        try {
            connectionManager.broadcast(message);
            log.debug("广播消息: messageId={}, messageType={}",
                    message.getId(), message.getMessageType().getSimpleName());
        } catch (Exception e) {
            log.error("广播消息失败: messageId={}", message.getId(), e);
        }
    }

    @Override
    public List<String> getAllConnectionIds() {
        return connectionManager.getAllConnectionIds();
    }

    @Override
    public int getActiveConnectionCount() {
        return connectionManager.getAllConnectionIdsCount();
    }

    @Override
    public Map<String, Object> getConnectionStatistics() {
        return connectionManager.getStatistics();
    }
} 