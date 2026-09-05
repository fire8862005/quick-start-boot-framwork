package org.dw.netty.core.management;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;

import lombok.extern.slf4j.Slf4j;

/**
 * 默认跨节点消息路由器。
 * <p>
 * 当前仅用于明确职责边界，实际跨节点投递能力仍待后续通过 Redis Pub/Sub、Stream 或 MQ 实现。
 */
@Slf4j
public class NoopCrossNodeMessageRouter implements CrossNodeMessageRouter {

    @Override
    public CompletionStage<SendResult> sendToRemote(String connectionId, String targetNodeId, Message message) {
        log.warn("跨节点单播尚未实现: targetNodeId={}, connectionId={}, messageId={}", targetNodeId, connectionId,
                message != null ? message.getId() : null);
        return CompletableFuture.completedFuture(SendResult.failed(targetNodeId, SendTargetType.NODE, SendRoute.REMOTE,
                SendStatus.FAILED, "cross-node routing is disabled"));
    }

    @Override
    public CompletionStage<List<SendResult>> broadcastToRemote(List<String> targetNodeIds, Message message) {
        Objects.requireNonNull(targetNodeIds, "targetNodeIds must not be null");
        int targetCount = targetNodeIds.size();
        log.warn("跨节点广播尚未实现: targetNodeCount={}, messageId={}", targetCount, message != null ? message.getId() : null);
        return CompletableFuture.completedFuture(targetNodeIds.stream()
            .map(nodeId -> SendResult.failed(nodeId, SendTargetType.NODE, SendRoute.REMOTE, SendStatus.FAILED,
                    "cross-node routing is disabled"))
            .toList());
    }

}
