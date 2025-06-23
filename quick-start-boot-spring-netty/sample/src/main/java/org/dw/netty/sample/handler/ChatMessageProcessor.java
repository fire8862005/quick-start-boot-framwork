package org.dw.netty.sample.handler;

import java.util.Map;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.ChatService;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天消息处理器
 * <p>
 * 使用CommandHandler模式处理聊天消息，不自动回复。
 * 消息根据类型分别进行处理：
 * - 私聊消息：发送给目标用户
 * - 群聊消息：广播给所有在线用户
 * <p>
 * 虽然这是CommandHandler，但处理完成后会手动发送确认响应。
 * 
 * @author praying
 * @date 2024/3/18 23:45
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessageProcessor extends AbstractCommandProcessor<ChatMessage> {
    
    private final ChatService chatService;
    private final NettyMessageService nettyMessageService;
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, ChatMessage message) {
        log.info("处理聊天消息: {}", message);
        
        try {
            // 验证用户是否在线
            if (!chatService.isUserOnline(message.getUsername())) {
                log.warn("用户 {} 不在线，无法发送消息", message.getUsername());
                sendErrorResponse(message, "用户不在线");
                return;
            }
            
            // 处理聊天消息
            if ("private".equals(message.getChatType())) {
                // 私聊消息
                handlePrivateChat(message);
            } else {
                // 群聊消息
                handlePublicChat(message);
            }
            
            // 手动发送成功响应
            sendSuccessResponse(message);
            
        } catch (IllegalArgumentException e) {
            // 参数错误，客户端问题
            log.warn("处理聊天消息参数错误: {}", e.getMessage());
            sendErrorResponse(message, "参数错误: " + e.getMessage());
        } catch (Exception e) {
            // 其他服务器错误
            log.error("处理聊天消息失败", e);
            sendErrorResponse(message, "处理消息失败: " + e.getMessage());
        }
    }
    
    /**
     * 处理私聊消息
     */
    private void handlePrivateChat(ChatMessage message) {
        if (message.getTargetUser() == null || message.getTargetUser().trim().isEmpty()) {
            throw new IllegalArgumentException("私聊消息必须指定目标用户");
        }
        
        if (!chatService.isUserOnline(message.getTargetUser())) {
            throw new IllegalArgumentException("目标用户不在线");
        }
        
        // 发送消息给目标用户
        chatService.sendPrivateMessage(message);
        log.info("私聊消息已发送: {} -> {}", message.getUsername(), message.getTargetUser());
    }
    
    /**
     * 处理群聊消息
     */
    private void handlePublicChat(ChatMessage message) {
        // 广播消息给所有在线用户
        chatService.broadcastMessage(message);
        log.info("群聊消息已广播: {}", message.getUsername());
    }
    
    /**
     * 手动发送成功响应
     * <p>
     * 虽然这是CommandHandler，但我们选择手动发送确认响应
     */
    private void sendSuccessResponse(ChatMessage message) {
        ResponseMessage response = ResponseMessage.success(
            Map.of(
                "messageId", message.getId(),
                "timestamp", System.currentTimeMillis()
            ),
            message.getId()
        );
        
        // 通过业务标识符发送响应
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
    
    /**
     * 手动发送错误响应
     * <p>
     * 处理异常情况时发送错误响应
     */
    private void sendErrorResponse(ChatMessage message, String errorMessage) {
        ResponseMessage response = ResponseMessage.error("400", errorMessage, message.getId());
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
} 