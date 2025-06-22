package org.dw.netty.handler;

import org.dw.netty.management.ConnectionManager;
import org.springframework.stereotype.Component;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接事件处理器
 * 
 * @author praying
 * @date 2024/3/17 22:58
 * @description ConnectionHandler
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConnectionHandler extends ChannelInboundHandlerAdapter {

    private final ConnectionManager connectionManager;

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        Channel channel = ctx.channel();
        try {
            connectionManager.add(channel);
            
            // 生成默认的业务标识符（可以在这里实现自定义的业务标识符生成逻辑）
            String defaultConnectionId = generateDefaultConnectionId(channel);
            connectionManager.add(channel, defaultConnectionId);
            
            log.info("客户端连接建立: {} -> {}", channel.remoteAddress(), defaultConnectionId);
            super.channelActive(ctx);
        } catch (Exception e) {
            log.error("连接建立过程中出现异常: {}", e.getMessage(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        Channel channel = ctx.channel();
        try {
            connectionManager.remove(channel);
            log.info("客户端连接断开: {}", channel.remoteAddress());
            super.channelInactive(ctx);
        } catch (Exception e) {
            log.error("连接断开过程中出现异常: {}", e.getMessage(), e);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(e);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("连接异常: {}", cause.getMessage(), cause);
        // 将异常传播到 GlobalExceptionHandler 进行统一处理
        ctx.fireExceptionCaught(cause);
    }

    /**
     * 生成默认的业务标识符
     * 这里可以根据实际业务需求自定义生成逻辑
     * 
     * @param channel 通道对象
     * @return 业务标识符
     */
    private String generateDefaultConnectionId(Channel channel) {
        // 默认使用 ChannelId 的短文本形式作为业务标识符
        // 在实际应用中，可以根据以下方式生成：
        // 1. 从客户端发送的认证消息中获取用户ID
        // 2. 使用客户端的IP地址和端口
        // 3. 使用时间戳和随机数
        // 4. 从数据库或缓存中获取用户标识
        
        String channelId = channel.id().asShortText();
        String remoteAddress = channel.remoteAddress() != null ? 
            channel.remoteAddress().toString() : "unknown";
        
        // 组合生成业务标识符
        return String.format("client_%s_%s", channelId, 
            remoteAddress.replaceAll("[^a-zA-Z0-9]", "_"));
    }
} 