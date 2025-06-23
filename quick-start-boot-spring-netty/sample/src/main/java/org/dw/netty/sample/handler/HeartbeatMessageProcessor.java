package org.dw.netty.sample.handler;

import java.util.Map;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.UserService;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 心跳消息处理器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description HeartbeatMessageHandler
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartbeatMessageProcessor extends AbstractCommandProcessor<HeartbeatMessage> {
    
    private final UserService userService;
    private final NettyMessageService nettyMessageService;
    
    @Override
    protected void doHandle(ChannelHandlerContext ctx, HeartbeatMessage message) {
        log.debug("处理心跳消息: {}", message);
        
        try {
            // 更新客户端活跃状态
            userService.updateClientStatus(message.getClientId(), message.getStatus());
            
            // 记录客户端版本信息
            if (message.getVersion() != null) {
                userService.updateClientVersion(message.getClientId(), message.getVersion());
            }
            
            // 发送心跳响应
            sendHeartbeatResponse(message);
            
        } catch (Exception e) {
            log.error("处理心跳消息失败", e);
            sendErrorResponse(message, "处理心跳失败: " + e.getMessage());
        }
    }
    
    /**
     * 发送心跳响应
     */
    private void sendHeartbeatResponse(HeartbeatMessage message) {
        ResponseMessage response = ResponseMessage.success(
            Map.of(
                "messageId", message.getId(),
                "timestamp", System.currentTimeMillis(),
                "serverTime", System.currentTimeMillis(),
                "status", "alive"
            ),
            message.getId()
        );
        
        // 通过客户端ID发送响应
        nettyMessageService.sendMessage(message.getClientId(), response);
    }
    
    /**
     * 发送错误响应
     */
    private void sendErrorResponse(HeartbeatMessage message, String errorMessage) {
        ResponseMessage response = ResponseMessage.error("400", errorMessage, message.getId());
        nettyMessageService.sendMessage(message.getClientId(), response);
    }
} 