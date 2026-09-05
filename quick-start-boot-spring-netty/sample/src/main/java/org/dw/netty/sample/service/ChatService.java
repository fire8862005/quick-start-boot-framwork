package org.dw.netty.sample.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.sample.message.ChatMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天服务类。
 * <p>
 * 仅负责 Sample 聊天消息的私聊发送与群聊广播， 在线状态查询统一收口到
 * {@link SampleSessionService}，避免继续在聊天服务中混入只读状态聚合职责。
 *
 * @author praying
 * @date 2024/06/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final SampleSessionService sampleSessionService;

    /**
     * 发送私聊消息。
     * @param message 聊天消息
     * @return 异步投递结果
     */
    public CompletionStage<SendResult> sendPrivateMessage(ChatMessage message) {
        if (message == null || message.getTargetUser() == null) {
            log.warn("无法发送私聊消息: 消息或目标用户为空");
            String target = message == null ? null : message.getTargetUser();
            return CompletableFuture.completedFuture(SendResult.failed(target, SendTargetType.ALIAS, SendRoute.NONE,
                    SendStatus.TARGET_NOT_FOUND, "消息或目标用户为空"));
        }

        String targetUser = message.getTargetUser();
        return sampleSessionService.sendMessageToUser(targetUser, message).thenApply(result -> {
            if (result.successful()) {
                log.debug("发送私聊消息: from={}, to={}, messageId={}", message.getUsername(), targetUser, message.getId());
            }
            else {
                log.warn("私聊消息投递失败: targetUser={}, status={}, reason={}", targetUser, result.status(),
                        result.failureMessage());
            }
            return result;
        });
    }

    /**
     * 广播消息。
     * @param chatMessage 聊天消息
     */
    public CompletionStage<BatchSendResult> broadcastMessage(ChatMessage chatMessage) {
        if (chatMessage == null) {
            log.warn("广播消息为空");
            return CompletableFuture.failedFuture(new IllegalArgumentException("广播消息不能为空"));
        }

        List<String> onlineUsersSnapshot = sampleSessionService.getOnlineUsers();
        List<CompletionStage<SendResult>> deliveries = onlineUsersSnapshot.stream()
            .filter(user -> !user.equals(chatMessage.getUsername()))
            .map(user -> sampleSessionService.sendMessageToUser(user, chatMessage))
            .toList();
        return collectDeliveries(deliveries).thenApply(results -> {
            log.debug("广播聊天消息: from={}, count={}, messageId={}", chatMessage.getUsername(), results.size(),
                    chatMessage.getId());
            return new BatchSendResult(results);
        });
    }

    private CompletionStage<List<SendResult>> collectDeliveries(List<CompletionStage<SendResult>> deliveries) {
        CompletionStage<List<SendResult>> collected = CompletableFuture.completedFuture(List.of());
        for (CompletionStage<SendResult> delivery : deliveries) {
            collected = collected.thenCombine(delivery, (results, result) -> {
                List<SendResult> updatedResults = new ArrayList<>(results);
                updatedResults.add(result);
                return List.copyOf(updatedResults);
            });
        }
        return collected;
    }

}
