package org.dw.netty.common.handle.in;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.constant.ProtocolNames;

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
 * 当前实现按协议直接构造“线上合法”的错误响应：
 * - `http`：返回合法 HTTP 响应
 * - `json-v1`：返回带长度头的 JSON 错误帧
 * - `string-v1`：返回行分隔字符串错误帧
 * - `protobuf`：由核心模块补齐合法 Protobuf 错误帧
 * - `binary`：返回合法 Raw Binary 错误帧
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@ChannelHandler.Sharable
public class GlobalExceptionHandler extends ChannelInboundHandlerAdapter {

    private final AtomicLong exceptionCount = new AtomicLong(0);
    private final AtomicLong connectionCloseCount = new AtomicLong(0);
    private final ProtocolExceptionResponseBuilder protocolExceptionResponseBuilder;

    public GlobalExceptionHandler() {
        this(new ProtocolExceptionResponseBuilder());
    }

    public GlobalExceptionHandler(ProtocolExceptionResponseBuilder protocolExceptionResponseBuilder) {
        this.protocolExceptionResponseBuilder = protocolExceptionResponseBuilder != null
                ? protocolExceptionResponseBuilder
                : new ProtocolExceptionResponseBuilder();
    }

    /**
     * 处理管道中传播的异常。
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        exceptionCount.incrementAndGet();

        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        if (isBusinessException(cause)) {
            handleBusinessException(ctx, cause, connectionId);
        } else if (isNetworkException(cause)) {
            handleNetworkException(ctx, cause, connectionId);
        } else if (cause instanceof DecoderException) {
            handleDecoderException(ctx, (DecoderException) cause, connectionId);
        } else if (cause instanceof EncoderException) {
            handleEncoderException(ctx, (EncoderException) cause, connectionId);
        } else {
            handleSystemException(ctx, cause, connectionId);
        }
    }

    /**
     * 处理业务异常。
     */
    private void handleBusinessException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.warn("业务异常: [连接={}]: {}", connectionId, cause.getMessage());

        String messageId = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).get();
        String messageType = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).get();
        String exceptionId = generateExceptionId();
        String errorCode = "BUSINESS_ERROR";
        String errorMessage = cause.getMessage();

        if (cause instanceof BaseException) {
            errorCode = ((BaseException) cause).getErrorCode();
        }

        writeProtocolErrorResponse(ctx, errorCode, errorMessage, messageId, messageType, exceptionId);
        log.debug("业务异常处理完成: [连接={}]", connectionId);
    }

    /**
     * 处理网络异常。
     */
    private void handleNetworkException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.info("网络异常: [连接={}]: {}", connectionId, cause.getMessage());
        closeConnection(ctx, "网络异常: " + cause.getMessage());
    }

    /**
     * 处理解码异常。
     */
    private void handleDecoderException(ChannelHandlerContext ctx, DecoderException cause, String connectionId) {
        log.warn("解码异常: [连接={}]: {}", connectionId, cause.getMessage());
        writeProtocolErrorResponse(ctx, "DECODE_ERROR", "消息解码失败", null, null, generateExceptionId());
        log.info("解码异常处理完成: [连接={}]", connectionId);
    }

    /**
     * 处理编码异常。
     */
    private void handleEncoderException(ChannelHandlerContext ctx, EncoderException cause, String connectionId) {
        log.warn("编码异常: [连接={}]: {}", connectionId, cause.getMessage());
        closeConnection(ctx, "编码异常: " + cause.getMessage());
    }

    /**
     * 处理系统异常。
     */
    private void handleSystemException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        log.error("系统异常: [连接={}]: {}", connectionId, cause.getMessage(), cause);

        String messageId = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).get();
        String messageType = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).get();
        writeProtocolErrorResponse(ctx, "SYSTEM_ERROR", "服务器内部错误", messageId, messageType, generateExceptionId());

        if (isConnectionClosingException(cause)) {
            closeConnection(ctx, "严重系统异常");
        } else {
            log.warn("系统异常处理完成，保持连接: [连接={}]", connectionId);
        }
    }

    /**
     * 检查是否为网络相关异常。
     */
    private boolean isNetworkException(Throwable cause) {
        return cause instanceof java.io.IOException || cause instanceof java.net.SocketException;
    }

    /**
     * 检查是否为业务异常。
     */
    private boolean isBusinessException(Throwable cause) {
        return cause instanceof BaseException;
    }

    /**
     * 检查是否为需要关闭连接的异常。
     */
    private boolean isConnectionClosingException(Throwable cause) {
        return cause instanceof OutOfMemoryError
                || cause instanceof SecurityException
                || cause instanceof IllegalStateException;
    }

    /**
     * 写出协议级错误响应。
     */
    private void writeProtocolErrorResponse(
            ChannelHandlerContext ctx,
            String errorCode,
            String errorMessage,
            String requestId,
            String requestType,
            String exceptionId) {

        try {
            if (!ctx.channel().isActive() || !ctx.channel().isWritable()) {
                return;
            }

            String protocolType = resolveProtocolType(ctx);
            Object response = protocolExceptionResponseBuilder.buildResponse(
                    protocolType,
                    errorCode,
                    errorMessage,
                    exceptionId,
                    requestId,
                    requestType);
            if (response == null) {
                log.warn("未能构造错误响应: protocol={}, exceptionId={}", protocolType, exceptionId);
                return;
            }

            ctx.channel().writeAndFlush(response).addListener(future -> {
                if (!future.isSuccess()) {
                    log.warn("发送错误响应失败 [ID: {}]: {}", exceptionId, future.cause().getMessage());
                    return;
                }
                log.debug("错误响应发送成功 [ID: {}, protocol={}]", exceptionId, protocolType);
                if (protocolExceptionResponseBuilder.shouldCloseAfterWrite(protocolType)) {
                    ctx.channel().close();
                }
            });
        } catch (Exception e) {
            log.warn("构建错误响应失败 [ID: {}]: {}", exceptionId, e.getMessage());
        }
    }

    /**
     * 解析当前通道协议类型。
     */
    private String resolveProtocolType(ChannelHandlerContext ctx) {
        String protocolType = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        if (hasText(protocolType)) {
            return protocolType;
        }

        List<String> handlerNames = ctx.pipeline().names();
        if (handlerNames.contains("httpCodec") || handlerNames.contains("httpServerHandler")) {
            return ProtocolNames.HTTP;
        }
        if (handlerNames.contains("protobufDecoder") || handlerNames.contains("protobufEncoder")) {
            return ProtocolNames.PROTOBUF;
        }
        if (handlerNames.contains("jsonToMessageDecoder") || handlerNames.contains("messageToJsonEncoder")) {
            return ProtocolNames.JSON_V1;
        }
        if (handlerNames.contains("stringToMessageDecoder") || handlerNames.contains("messageToStringEncoder")) {
            return ProtocolNames.STRING_V1;
        }
        if (handlerNames.contains("rawBinaryDecoder") || handlerNames.contains("rawBinaryEncoder")) {
            return ProtocolNames.RAW_BINARY;
        }
        return null;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * 生成唯一异常ID。
     */
    private String generateExceptionId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * 正常关闭连接。
     */
    private void closeConnection(ChannelHandlerContext ctx, String reason) {
        try {
            String channelId = ctx.channel().id().asShortText();
            log.info("关闭连接 [Channel: {}], 原因: {}", channelId, reason);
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
     * 强制关闭连接。
     */
    private void forceCloseConnection(ChannelHandlerContext ctx) {
        try {
            String channelId = ctx.channel().id().asShortText();
            log.warn("强制关闭连接 [Channel: {}]", channelId);
            ctx.channel().close();
            connectionCloseCount.incrementAndGet();
        } catch (Exception e) {
            log.error("强制关闭连接失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 获取异常统计信息。
     */
    public long getExceptionCount() {
        return exceptionCount.get();
    }

    /**
     * 获取连接关闭统计信息。
     */
    public long getConnectionCloseCount() {
        return connectionCloseCount.get();
    }

    /**
     * 重置统计信息。
     */
    public void resetStatistics() {
        exceptionCount.set(0);
        connectionCloseCount.set(0);
    }
}
