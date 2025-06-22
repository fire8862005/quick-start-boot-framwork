package org.dw.netty.handler;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.management.ConnectionManager;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import lombok.extern.slf4j.Slf4j;

/**
 * 全局异常处理器，作为 Netty 管道的最后一道防线
 * 负责捕获和处理所有未被其他处理器处理的异常
 * 
 * @author praying
 * @date 2024/3/18 21:18
 * @description GlobalExceptionHandler
 */
@Slf4j
@Component
@ChannelHandler.Sharable
public class GlobalExceptionHandler extends ChannelInboundHandlerAdapter {

    private final ConnectionManager connectionManager;
    private final AtomicLong exceptionCount = new AtomicLong(0);
    private final AtomicLong connectionCloseCount = new AtomicLong(0);

    public GlobalExceptionHandler(ConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        long exceptionId = exceptionCount.incrementAndGet();
        
        try {
            // 记录异常详情
            log.error("全局异常处理器捕获异常 [ID: {}], Channel: {}, 远程地址: {}, 异常类型: {}", 
                exceptionId, ctx.channel().id(), ctx.channel().remoteAddress(), 
                cause.getClass().getSimpleName(), cause);
            
            // 根据异常类型进行分类处理
            handleExceptionByType(ctx, cause, exceptionId);
            
        } catch (Exception e) {
            // 如果异常处理过程中又出现异常，记录并强制关闭连接
            log.error("异常处理过程中出现二次异常 [ID: {}], 强制关闭连接", exceptionId, e);
            forceCloseConnection(ctx);
        }
    }

    /**
     * 根据异常类型进行分类处理
     */
    private void handleExceptionByType(ChannelHandlerContext ctx, Throwable cause, long exceptionId) {
        String channelId = ctx.channel().id().asShortText();
        
        if (cause instanceof DecoderException) {
            handleDecoderException(ctx, (DecoderException) cause, exceptionId, channelId);
        } else if (cause instanceof EncoderException) {
            handleEncoderException(ctx, (EncoderException) cause, exceptionId, channelId);
        } else if (cause instanceof IllegalArgumentException) {
            handleIllegalArgumentException(ctx, (IllegalArgumentException) cause, exceptionId, channelId);
        } else if (cause instanceof OutOfMemoryError) {
            handleOutOfMemoryError(ctx, (OutOfMemoryError) cause, exceptionId, channelId);
        } else if (cause instanceof SecurityException) {
            handleSecurityException(ctx, (SecurityException) cause, exceptionId, channelId);
        } else {
            handleGenericException(ctx, cause, exceptionId, channelId);
        }
    }

    /**
     * 处理解码异常
     */
    private void handleDecoderException(ChannelHandlerContext ctx, DecoderException cause, 
                                       long exceptionId, String channelId) {
        log.warn("解码异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 发送错误响应给客户端
        sendErrorResponse(ctx, "DECODE_ERROR", "消息解码失败", exceptionId);
        
        // 解码异常通常不需要关闭连接，让客户端重试
        log.info("解码异常处理完成 [ID: {}, Channel: {}], 保持连接", exceptionId, channelId);
    }

    /**
     * 处理编码异常
     */
    private void handleEncoderException(ChannelHandlerContext ctx, EncoderException cause, 
                                       long exceptionId, String channelId) {
        log.warn("编码异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 编码异常通常表示服务器内部问题，需要关闭连接
        log.info("编码异常处理完成 [ID: {}, Channel: {}], 关闭连接", exceptionId, channelId);
        closeConnection(ctx, "编码异常");
    }

    /**
     * 处理非法参数异常
     */
    private void handleIllegalArgumentException(ChannelHandlerContext ctx, IllegalArgumentException cause, 
                                               long exceptionId, String channelId) {
        log.warn("非法参数异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 发送错误响应
        sendErrorResponse(ctx, "INVALID_PARAMETER", "参数错误", exceptionId);
        
        // 参数错误通常不需要关闭连接
        log.info("非法参数异常处理完成 [ID: {}, Channel: {}], 保持连接", exceptionId, channelId);
    }

    /**
     * 处理内存溢出异常
     */
    private void handleOutOfMemoryError(ChannelHandlerContext ctx, OutOfMemoryError cause, 
                                       long exceptionId, String channelId) {
        log.error("内存溢出异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 内存溢出是严重问题，需要立即关闭连接并记录
        log.error("检测到内存溢出，建议检查系统内存使用情况");
        forceCloseConnection(ctx);
    }

    /**
     * 处理安全异常
     */
    private void handleSecurityException(ChannelHandlerContext ctx, SecurityException cause, 
                                        long exceptionId, String channelId) {
        log.warn("安全异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 安全异常需要立即关闭连接
        sendErrorResponse(ctx, "SECURITY_ERROR", "安全验证失败", exceptionId);
        closeConnection(ctx, "安全异常");
    }

    /**
     * 处理通用异常
     */
    private void handleGenericException(ChannelHandlerContext ctx, Throwable cause, 
                                       long exceptionId, String channelId) {
        log.error("通用异常 [ID: {}, Channel: {}]: {}", exceptionId, channelId, cause.getMessage());
        
        // 对于未知异常，发送错误响应并关闭连接
        sendErrorResponse(ctx, "INTERNAL_ERROR", "内部服务器错误", exceptionId);
        closeConnection(ctx, "通用异常");
    }

    /**
     * 发送错误响应给客户端
     */
    private void sendErrorResponse(ChannelHandlerContext ctx, String errorCode, String errorMessage, long exceptionId) {
        try {
            if (ctx.channel().isActive() && ctx.channel().isWritable()) {
                // 构建错误响应
                String errorResponse = String.format(
                    "{\"error\":{\"code\":\"%s\",\"message\":\"%s\",\"exceptionId\":\"%d\",\"timestamp\":\"%s\"}}",
                    errorCode, errorMessage, exceptionId, System.currentTimeMillis()
                );
                
                ByteBuf responseBuffer = Unpooled.copiedBuffer(errorResponse, StandardCharsets.UTF_8);
                ctx.writeAndFlush(responseBuffer).addListener(future -> {
                    if (!future.isSuccess()) {
                        log.warn("发送错误响应失败 [ID: {}]: {}", exceptionId, future.cause().getMessage());
                    } else {
                        log.debug("错误响应发送成功 [ID: {}]", exceptionId);
                    }
                });
            }
        } catch (Exception e) {
            log.warn("构建错误响应失败 [ID: {}]: {}", exceptionId, e.getMessage());
        }
    }

    /**
     * 正常关闭连接
     */
    private void closeConnection(ChannelHandlerContext ctx, String reason) {
        try {
            String channelId = ctx.channel().id().asShortText();
            log.info("关闭连接 [Channel: {}], 原因: {}", channelId, reason);
            
            // 从连接管理器中移除
            connectionManager.remove(ctx.channel());
            
            // 关闭连接
            ctx.close().addListener(future -> {
                if (future.isSuccess()) {
                    connectionCloseCount.incrementAndGet();
                    log.debug("连接关闭成功 [Channel: {}]", channelId);
                } else {
                    log.warn("连接关闭失败 [Channel: {}]: {}", channelId, future.cause().getMessage());
                }
            });
        } catch (Exception e) {
            log.error("关闭连接过程中出现异常: {}", e.getMessage(), e);
            forceCloseConnection(ctx);
        }
    }

    /**
     * 强制关闭连接（用于严重异常）
     */
    private void forceCloseConnection(ChannelHandlerContext ctx) {
        try {
            String channelId = ctx.channel().id().asShortText();
            log.warn("强制关闭连接 [Channel: {}]", channelId);
            
            // 强制从连接管理器中移除
            connectionManager.remove(ctx.channel());
            
            // 强制关闭连接
            ctx.channel().close();
            connectionCloseCount.incrementAndGet();
            
        } catch (Exception e) {
            log.error("强制关闭连接失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 获取异常统计信息
     */
    public long getExceptionCount() {
        return exceptionCount.get();
    }

    /**
     * 获取连接关闭统计信息
     */
    public long getConnectionCloseCount() {
        return connectionCloseCount.get();
    }

    /**
     * 重置统计信息
     */
    public void resetStatistics() {
        exceptionCount.set(0);
        connectionCloseCount.set(0);
    }
} 