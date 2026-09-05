package org.dw.netty.core.message;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.ConnectionStatistics;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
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

    private final ConnectionMessagingService connectionMessagingService;

    private final ConnectionAliasRegistry connectionAliasRegistry;

    @Override
    public boolean bindConnectionAlias(String aliasNamespace, String alias, String connectionId) {
        return connectionAliasRegistry.bindAlias(aliasNamespace, alias, connectionId);
    }

    @Override
    public boolean unbindConnectionAlias(String aliasNamespace, String alias) {
        return connectionAliasRegistry.unbindAlias(aliasNamespace, alias);
    }

    @Override
    public CompletionStage<SendResult> send(String connectionId, Message message) {
        return connectionMessagingService.send(connectionId, message);
    }

    @Override
    public CompletionStage<SendResult> sendByAlias(String aliasNamespace, String alias, Message message) {
        requireText(aliasNamespace, "aliasNamespace");
        requireText(alias, "alias");
        Objects.requireNonNull(message, "message must not be null");
        String resolvedConnectionId = connectionAliasRegistry.resolveConnectionId(aliasNamespace, alias);
        if (resolvedConnectionId == null || resolvedConnectionId.isBlank()) {
            return CompletableFuture.completedFuture(SendResult.failed(alias, SendTargetType.ALIAS, SendRoute.NONE,
                    SendStatus.TARGET_NOT_FOUND, "alias not found in namespace " + aliasNamespace));
        }
        return connectionMessagingService.send(resolvedConnectionId, message)
            .thenApply(result -> new SendResult(alias, SendTargetType.ALIAS, result.route(), result.status(),
                    result.failureMessage()));
    }

    @Override
    public CompletionStage<BatchSendResult> sendToMultiple(List<String> connectionIds, Message message) {
        return connectionMessagingService.sendToMultiple(connectionIds, message);
    }

    @Override
    public CompletionStage<BroadcastResult> broadcast(Message message) {
        return connectionMessagingService.broadcast(message);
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
    public ConnectionStatistics getConnectionStatistics() {
        return connectionMessagingService.getConnectionStatistics();
    }

    private void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

}
