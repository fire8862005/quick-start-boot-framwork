package org.dw.netty.core.message;

import java.util.List;
import java.util.Map;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;

import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 消息服务默认实现。
 * <p>
 * API 层只定义契约，真实连接注册、别名解析和消息投递在 core 层组合完成。
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultNettyMessageService implements NettyMessageService {

    private final ConnectionRegistrationService connectionRegistrationService;
    private final ConnectionMessagingService connectionMessagingService;
    private final ConnectionAliasRegistry connectionAliasRegistry;

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        return connectionRegistrationService.registerConnection(connectionId, channel);
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        connectionAliasRegistry.unbindAll(connectionId);
        return connectionRegistrationService.unregisterConnection(connectionId);
    }

    @Override
    public boolean bindConnectionAlias(String aliasNamespace, String alias, String connectionId) {
        return connectionAliasRegistry.bindAlias(aliasNamespace, alias, connectionId);
    }

    @Override
    public boolean unbindConnectionAlias(String aliasNamespace, String alias) {
        return connectionAliasRegistry.unbindAlias(aliasNamespace, alias);
    }

    @Override
    public void sendMessage(String connectionId, Message message) {
        try {
            connectionMessagingService.sendMessage(connectionId, message);
        } catch (Exception e) {
            log.error("发送消息失败: target={}, messageId={}", connectionId, message.getId(), e);
        }
    }

    @Override
    public void sendMessageByAlias(String aliasNamespace, String alias, Message message) {
        String resolvedConnectionId = connectionAliasRegistry.resolveConnectionId(aliasNamespace, alias);
        if (resolvedConnectionId == null || resolvedConnectionId.isBlank()) {
            log.warn("发送消息失败: 未找到别名映射, namespace={}, alias={}, messageId={}",
                    aliasNamespace, alias, message.getId());
            return;
        }
        try {
            connectionMessagingService.sendMessage(resolvedConnectionId, message);
        } catch (Exception e) {
            log.error("按别名发送消息失败: namespace={}, alias={}, resolvedTarget={}, messageId={}",
                    aliasNamespace, alias, resolvedConnectionId, message.getId(), e);
        }
    }

    @Override
    public void sendMessageToMultipleByIds(List<String> connectionIds, Message message) {
        try {
            connectionMessagingService.sendToMultipleByIds(connectionIds, message);
        } catch (Exception e) {
            log.error("批量发送消息失败: targets={}, messageId={}",
                    connectionIds.size(), message.getId(), e);
        }
    }

    @Override
    public void broadcastMessage(Message message) {
        try {
            connectionMessagingService.broadcast(message);
            log.debug("广播消息: messageId={}, messageType={}",
                    message.getId(), message.getMessageType().getSimpleName());
        } catch (Exception e) {
            log.error("广播消息失败: messageId={}", message.getId(), e);
        }
    }

    @Override
    public List<String> getAllConnectionIds() {
        return connectionMessagingService.getAllConnectionIds();
    }

    @Override
    public int getActiveConnectionCount() {
        return connectionMessagingService.getAllConnectionCount();
    }

    @Override
    public Map<String, Object> getConnectionStatistics() {
        return connectionMessagingService.getConnectionStatistics();
    }
}
