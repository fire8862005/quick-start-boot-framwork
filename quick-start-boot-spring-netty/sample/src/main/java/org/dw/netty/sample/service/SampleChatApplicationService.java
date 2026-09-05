package org.dw.netty.sample.service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例聊天应用服务。
 * <p>
 * 负责承接 Sample 聊天消息对应的业务校验、私聊/广播分流和确认响应构建逻辑， 让聊天处理器退化为单纯的接入层适配器。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleChatApplicationService {

    private final ChatService chatService;

    private final SampleSessionService sampleSessionService;

    /**
     * 处理示例聊天消息并返回响应投递方案。
     */
    public CompletionStage<SampleReplyPlan> handleInboundMessage(ChatMessage message) {
        if (message == null) {
            return CompletableFuture
                .completedFuture(SampleReplyPlan.currentConnection(ResponseMessage.error("400", "聊天消息不能为空")));
        }

        log.info("处理示例聊天消息: {}", message);
        try {
            validateHasText(message.getUsername(), "发送者不能为空");
            if (!sampleSessionService.isUserOnline(message.getUsername())) {
                throw new IllegalArgumentException("用户不在线");
            }

            CompletionStage<Void> delivery = isPrivateChat(message) ? handlePrivateChat(message)
                    : handlePublicChat(message);
            return delivery.handle(
                    (ignored, throwable) -> throwable == null
                            ? createReplyPlan(message,
                                    ResponseMessage.success(Map.of("messageId", message.getId(), "timestamp",
                                            System.currentTimeMillis()), message.getId()))
                            : createFailureReplyPlan(message, throwable));
        }
        catch (IllegalArgumentException e) {
            log.warn("处理示例聊天消息参数错误: {}", e.getMessage());
            return CompletableFuture.completedFuture(
                    createReplyPlan(message, ResponseMessage.error("400", "参数错误: " + e.getMessage(), message.getId())));
        }
        catch (Exception e) {
            log.error("处理示例聊天消息失败", e);
            return CompletableFuture.completedFuture(createReplyPlan(message,
                    ResponseMessage.error("400", "处理消息失败: " + e.getMessage(), message.getId())));
        }
    }

    /**
     * 处理私聊业务。
     */
    private CompletionStage<Void> handlePrivateChat(ChatMessage message) {
        validateHasText(message.getTargetUser(), "私聊消息必须指定目标用户");
        return chatService.sendPrivateMessage(message).thenAccept(result -> {
            if (!result.successful()) {
                throw new IllegalArgumentException("目标用户不在线");
            }
            log.info("示例私聊消息已发送: {} -> {}", message.getUsername(), message.getTargetUser());
        });
    }

    /**
     * 处理广播业务。
     */
    private CompletionStage<Void> handlePublicChat(ChatMessage message) {
        return chatService.broadcastMessage(message).thenAccept(result -> {
            if (result.succeededCount() != result.attemptedCount()) {
                throw new IllegalStateException("部分广播消息投递失败");
            }
            log.info("示例群聊消息已广播: {}", message.getUsername());
        });
    }

    private SampleReplyPlan createFailureReplyPlan(ChatMessage message, Throwable throwable) {
        Throwable cause = unwrapCompletionException(throwable);
        if (cause instanceof IllegalArgumentException) {
            log.warn("处理示例聊天消息参数错误: {}", cause.getMessage());
            return createReplyPlan(message,
                    ResponseMessage.error("400", "参数错误: " + cause.getMessage(), message.getId()));
        }
        log.error("处理示例聊天消息失败", cause);
        return createReplyPlan(message, ResponseMessage.error("400", "处理消息失败: " + cause.getMessage(), message.getId()));
    }

    private Throwable unwrapCompletionException(Throwable throwable) {
        return throwable.getCause() == null ? throwable : throwable.getCause();
    }

    private SampleReplyPlan createReplyPlan(ChatMessage message, ResponseMessage responseMessage) {
        if (message != null && sampleSessionService.isUserOnline(message.getUsername())) {
            return SampleReplyPlan.usernameAlias(message.getUsername(), responseMessage);
        }
        return SampleReplyPlan.currentConnection(responseMessage);
    }

    private boolean isPrivateChat(ChatMessage message) {
        return "private".equals(message.getChatType());
    }

    private void validateHasText(String value, String errorMessage) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(errorMessage);
        }
    }

}
