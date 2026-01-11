package org.dw.netty.common.handle.in;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.common.constant.ChannelAttributes;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.exception.BaseException;

/**
 * 全局异常处理器
 * <p>
 * 作为管道中的最后一个入站处理器，捕获所有未处理的异常，
 * 防止异常传播导致连接意外关闭。
 * <p>
 * 异常处理策略根据异常类型定制：
 * - 对于业务异常，转换为错误响应发送给客户端
 * - 对于网络异常，记录日志并关闭连接
 * - 对于系统异常，记录日志并发送通用错误响应
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@ChannelHandler.Sharable
public class GlobalExceptionHandler extends ChannelInboundHandlerAdapter {

    private final AtomicLong exceptionCount = new AtomicLong(0);
    private final AtomicLong connectionCloseCount = new AtomicLong(0);

    public GlobalExceptionHandler( ) {
    }

    /**
     * 处理管道中传播的异常
     * <p>
     * 作为最后的防线，捕获所有其他处理器未处理的异常
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        // 增加异常计数
        exceptionCount.incrementAndGet();
        
        // 获取连接ID
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        
        // 根据异常类型进行处理
        if (isBusinessException(cause)) {
            // 业务异常 - 发送错误响应
            handleBusinessException(ctx, cause, connectionId);
        } else if (isNetworkException(cause)) {
            // 网络异常 - 关闭连接
            handleNetworkException(ctx, cause, connectionId);
        } else if (cause instanceof DecoderException) {
            // 解码异常 - 特殊处理
            handleDecoderException(ctx, (DecoderException) cause, connectionId);
        } else if (cause instanceof EncoderException) {
            // 编码异常 - 特殊处理
            handleEncoderException(ctx, (EncoderException) cause, connectionId);
        } else {
            // 系统异常 - 发送通用错误响应
            handleSystemException(ctx, cause, connectionId);
        }
    }
    
    /**
     * 处理业务异常
     * 
     * @param ctx 通道上下文
     * @param cause 异常
     * @param connectionId 连接ID
     */
    private void handleBusinessException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.warn("业务异常: [连接={}]: {}", connectionId, cause.getMessage());
        
        // 从当前处理的上下文中获取相关信息
        String messageId = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).get();
        String messageType = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).get();
        
        // 构造并发送业务错误响应
        String exceptionId = generateExceptionId();
        String errorCode = "BUSINESS_ERROR";
        String errorMessage = cause.getMessage();
        
        // 如果是BusinessException，提取错误码
        if (cause instanceof BaseException) {
            errorCode = ((BaseException) cause).getErrorCode();
            errorMessage = cause.getMessage();
        }
        
        // 发送适合当前请求的错误响应
        if (messageId != null) {
            log.debug("为请求[{}]生成错误响应", messageId);
            sendErrorResponseForRequest(ctx, errorCode, errorMessage, messageId, messageType, exceptionId);
        } else {
            // 没有消息ID时使用通用响应
            sendErrorResponse(ctx, errorCode, errorMessage, exceptionId);
        }
        
        // 业务异常通常不需要关闭连接
        log.debug("业务异常处理完成: [连接={}]", connectionId);
    }
    
    /**
     * 处理网络异常
     * 
     * @param ctx 通道上下文
     * @param cause 异常
     * @param connectionId 连接ID
     */
    private void handleNetworkException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.info("网络异常: [连接={}]: {}", connectionId, cause.getMessage());
        
        // 网络异常需要关闭连接
        closeConnection(ctx, "网络异常: " + cause.getMessage());
    }
    
    /**
     * 处理解码异常
     * 
     * @param ctx 通道上下文
     * @param cause 解码异常
     * @param connectionId 连接ID
     */
    private void handleDecoderException(ChannelHandlerContext ctx, DecoderException cause, String connectionId) {
        log.warn("解码异常: [连接={}]: {}", connectionId, cause.getMessage());
        
        // 发送解码错误响应
        String exceptionId = generateExceptionId();
        sendErrorResponse(ctx, "DECODE_ERROR", "消息解码失败", exceptionId);
        
        // 解码异常通常不需要关闭连接，让客户端重试
        log.info("解码异常处理完成: [连接={}]", connectionId);
    }
    
    /**
     * 处理编码异常
     * 
     * @param ctx 通道上下文
     * @param cause 编码异常
     * @param connectionId 连接ID
     */
    private void handleEncoderException(ChannelHandlerContext ctx, EncoderException cause, String connectionId) {
        log.warn("编码异常: [连接={}]: {}", connectionId, cause.getMessage());
        
        // 编码异常通常表示服务器内部问题，需要关闭连接
        closeConnection(ctx, "编码异常: " + cause.getMessage());
    }
    
    /**
     * 处理系统异常
     * 
     * @param ctx 通道上下文
     * @param cause 异常
     * @param connectionId 连接ID
     */
    private void handleSystemException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.error("系统异常: [连接={}]: {}", connectionId, cause.getMessage(), cause);
        
        // 从当前处理的上下文中获取相关信息
        String messageId = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).get();
        String messageType = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).get();
        
        // 发送系统错误响应
        String exceptionId = generateExceptionId();
        
        // 发送适合当前请求的错误响应
        if (messageId != null) {
            log.debug("为请求[{}]生成系统错误响应", messageId);
            sendErrorResponseForRequest(ctx, "SYSTEM_ERROR", "服务器内部错误", messageId, messageType, exceptionId);
        } else {
            // 没有消息ID时使用通用响应
            sendErrorResponse(ctx, "SYSTEM_ERROR", "服务器内部错误", exceptionId);
        }
        
        // 根据异常严重程度决定是否关闭连接
        if (isConnectionClosingException(cause)) {
            closeConnection(ctx, "严重系统异常");
        } else {
            log.warn("系统异常处理完成，保持连接: [连接={}]", connectionId);
        }
    }
    
    /**
     * 检查是否为网络相关异常
     *
     * @param cause 异常对象
     * @return 如果是网络异常返回true
     */
    private boolean isNetworkException(Throwable cause) {
        // 判断是否为网络相关异常
        return cause instanceof java.io.IOException ||
               cause instanceof java.net.SocketException;
    }
    
    /**
     * 检查是否为业务异常
     *
     * @param cause 异常对象
     * @return 如果是业务异常返回true
     */
    private boolean isBusinessException(Throwable cause) {
        // 判断是否为业务异常
        return cause instanceof BaseException;
    }
    
    /**
     * 检查是否为需要关闭连接的异常
     * 
     * @param cause 异常对象
     * @return 如果需要关闭连接返回true
     */
    private boolean isConnectionClosingException(Throwable cause) {
        // 判断是否为严重到需要关闭连接的系统异常
        return cause instanceof OutOfMemoryError ||
               cause instanceof SecurityException || 
               cause instanceof IllegalStateException;
    }
    
    /**
     * 发送错误响应给客户端
     */
    private void sendErrorResponse(ChannelHandlerContext ctx, String errorCode, String errorMessage, String exceptionId) {
        try {
            if (ctx.channel().isActive() && ctx.channel().isWritable()) {
                // 构建错误响应
                String errorResponse = String.format(
                    "{\"error\":{\"code\":\"%s\",\"message\":\"%s\",\"exceptionId\":\"%s\",\"timestamp\":\"%s\"}}",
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
     * 根据请求类型发送适当的错误响应
     * 
     * @param ctx 通道上下文
     * @param errorCode 错误代码
     * @param errorMessage 错误消息
     * @param requestId 请求ID
     * @param messageType 消息类型
     * @param exceptionId 异常ID
     */
    private void sendErrorResponseForRequest(ChannelHandlerContext ctx, String errorCode, String errorMessage, 
                                           String requestId, String messageType, String exceptionId) {
        try {
            if (messageType != null) {
                log.debug("为{}类型消息生成错误响应", messageType);
                
                // 这里可以根据消息类型创建特定格式的错误响应对象
                // 然后序列化并发送
                
                // 默认情况下使用通用的JSON错误响应
                String errorResponse = String.format(
                    "{\"error\":{\"code\":\"%s\",\"message\":\"%s\",\"exceptionId\":\"%s\",\"timestamp\":\"%s\",\"requestId\":\"%s\"}}",
                    errorCode, errorMessage, exceptionId, System.currentTimeMillis(), requestId
                );
                
                ByteBuf responseBuffer = Unpooled.copiedBuffer(errorResponse, StandardCharsets.UTF_8);
                ctx.writeAndFlush(responseBuffer).addListener(future -> {
                    if (!future.isSuccess()) {
                        log.warn("发送错误响应失败 [ID: {}]: {}", exceptionId, future.cause().getMessage());
                    } else {
                        log.debug("错误响应发送成功 [ID: {}]", exceptionId);
                    }
                });
            } else {
                // 没有当前消息类型，使用默认响应
                sendErrorResponse(ctx, errorCode, errorMessage, exceptionId);
            }
        } catch (Exception e) {
            log.warn("生成特定类型错误响应失败: {}", e.getMessage());
            // 回退到默认响应
            sendErrorResponse(ctx, errorCode, errorMessage, exceptionId);
        }
    }

    /**
     * 生成唯一的异常ID
     * 
     * @return 异常ID
     */
    private String generateExceptionId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * 正常关闭连接
     */
    private void closeConnection(ChannelHandlerContext ctx, String reason) {
        try {
            String channelId = ctx.channel().id().asShortText();
            log.info("关闭连接 [Channel: {}], 原因: {}", channelId, reason);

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