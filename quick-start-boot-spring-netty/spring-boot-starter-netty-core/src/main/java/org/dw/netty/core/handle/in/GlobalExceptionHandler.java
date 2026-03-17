package org.dw.netty.core.handle.in;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.springframework.util.StringUtils;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.exception.BaseException;

/**
 * 全局异常处理器。
 * <p>
 * 作为管道中的最后一个入站处理器，负责统一异常分类，并委托当前协议定义构造合法错误响应。
 */
@Slf4j
@ChannelHandler.Sharable
public class GlobalExceptionHandler extends ChannelInboundHandlerAdapter {

    private final AtomicLong exceptionCount = new AtomicLong(0);
    private final AtomicLong connectionCloseCount = new AtomicLong(0);
    private final ProtocolDefinitionRegistry protocolDefinitionRegistry;
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public GlobalExceptionHandler(ProtocolDefinitionRegistry protocolDefinitionRegistry) {
        this(protocolDefinitionRegistry, null);
    }

    public GlobalExceptionHandler(ProtocolDefinitionRegistry protocolDefinitionRegistry,
                                  NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.protocolDefinitionRegistry = protocolDefinitionRegistry;
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        exceptionCount.incrementAndGet();

        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        // 这里按“业务 / 网络 / 编解码 / 系统”四类统一归口，
        // 让不同协议最终都遵守同一套异常处理策略。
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

    private void handleBusinessException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        logHandledException(ctx, NettyExceptionCategory.BUSINESS, NettyExceptionHandlingAction.WRITE_PROTOCOL_ERROR,
                connectionId, cause);

        String messageId = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).get();
        String messageType = ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).get();
        String exceptionId = generateExceptionId();
        String errorCode = "BUSINESS_ERROR";
        String errorMessage = cause.getMessage();

        if (cause instanceof BaseException baseException) {
            errorCode = baseException.getErrorCode();
        }

        writeProtocolErrorResponse(ctx, errorCode, errorMessage, messageId, messageType, exceptionId, cause);
        log.debug("业务异常处理完成: [连接={}]", connectionId);
    }

    private void handleNetworkException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        logHandledException(ctx, NettyExceptionCategory.CONNECTION_ROUTE, NettyExceptionHandlingAction.CLOSE_CONNECTION,
                connectionId, cause);
        closeConnection(ctx, "网络异常: " + cause.getMessage());
    }

    private void handleDecoderException(ChannelHandlerContext ctx, DecoderException cause, String connectionId) {
        logHandledException(ctx, NettyExceptionCategory.CODEC, NettyExceptionHandlingAction.WRITE_PROTOCOL_ERROR,
                connectionId, cause);
        writeProtocolErrorResponse(ctx, "DECODE_ERROR", "消息解码失败", null, null, generateExceptionId(), cause);
        log.info("解码异常处理完成: [连接={}]", connectionId);
    }

    private void handleEncoderException(ChannelHandlerContext ctx, EncoderException cause, String connectionId) {
        logHandledException(ctx, NettyExceptionCategory.CODEC, NettyExceptionHandlingAction.CLOSE_CONNECTION,
                connectionId, cause);
        closeConnection(ctx, "编码异常: " + cause.getMessage());
    }

    private void handleSystemException(ChannelHandlerContext ctx, Throwable cause, String connectionId) {
        logHandledException(ctx, NettyExceptionCategory.SYSTEM, NettyExceptionHandlingAction.WRITE_PROTOCOL_ERROR,
                connectionId, cause);
        writeProtocolErrorResponse(ctx, "SYSTEM_ERROR", "系统内部错误", null, null, generateExceptionId(), cause);

        if (isConnectionClosingException(cause)) {
            closeConnection(ctx, "严重系统异常");
        } else {
            log.warn("系统异常处理完成，保持连接: [连接={}]", connectionId);
        }
    }

    private boolean isNetworkException(Throwable cause) {
        return cause instanceof java.io.IOException || cause instanceof java.net.SocketException;
    }

    private boolean isBusinessException(Throwable cause) {
        return cause instanceof BaseException;
    }

    private boolean isConnectionClosingException(Throwable cause) {
        return cause instanceof OutOfMemoryError
                || cause instanceof SecurityException
                || cause instanceof IllegalStateException;
    }

    private void writeProtocolErrorResponse(
            ChannelHandlerContext ctx,
            String errorCode,
            String errorMessage,
            String requestId,
            String requestType,
            String exceptionId,
            Throwable cause) {

        try {
            if (!ctx.channel().isActive() || !ctx.channel().isWritable()) {
                return;
            }

            // 错误响应由当前协议定义自己构造，避免 HTTP、JSON、Protobuf 各写一套异常回包逻辑。
            String protocolName = resolveProtocolName(ctx);
            ProtocolDefinition protocolDefinition = protocolDefinitionRegistry.getDefinition(protocolName);
            if (protocolDefinition == null) {
                log.warn("未找到协议定义，无法构造错误响应: protocol={}, exceptionId={}", protocolName, exceptionId);
                return;
            }

            ProtocolErrorContext errorContext = new ProtocolErrorContext(
                    protocolName,
                    errorCode,
                    errorMessage,
                    exceptionId,
                    requestId,
                    requestType,
                    cause);
            Object response = protocolDefinition.buildErrorResponse(errorContext);
            if (response == null) {
                log.warn("协议定义未返回错误响应: protocol={}, exceptionId={}", protocolName, exceptionId);
                return;
            }

            ctx.channel().writeAndFlush(response).addListener(future -> {
                if (!future.isSuccess()) {
                    log.warn("发送错误响应失败 [ID: {}]: {}", exceptionId, future.cause().getMessage());
                    return;
                }
                log.debug("错误响应发送成功 [ID: {}, protocol={}]", exceptionId, protocolName);
                if (protocolDefinition.shouldCloseAfterErrorWrite()) {
                    ctx.channel().close();
                }
            });
        } catch (Exception e) {
            log.warn("构建错误响应失败 [ID: {}]: {}", exceptionId, e.getMessage());
        }
    }

    private String resolveProtocolName(ChannelHandlerContext ctx) {
        String protocolType = ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
        if (StringUtils.hasText(protocolType)) {
            return protocolType;
        }
        // 如果 attr 里还没来得及写入协议类型，就退化为按 pipeline 特征猜测当前协议。
        if (ctx.pipeline().names().contains("httpCodec") || ctx.pipeline().names().contains("httpServerHandler")) {
            return ProtocolNames.HTTP;
        }
        if (ctx.pipeline().names().contains("protobufDecoder") || ctx.pipeline().names().contains("protobufEncoder")) {
            return ProtocolNames.PROTOBUF;
        }
        if (ctx.pipeline().names().contains("jsonToMessageDecoder") || ctx.pipeline().names().contains("messageToJsonEncoder")) {
            return ProtocolNames.JSON;
        }
        if (ctx.pipeline().names().contains("stringToMessageDecoder") || ctx.pipeline().names().contains("messageToStringEncoder")) {
            return ProtocolNames.STRING;
        }
        if (ctx.pipeline().names().contains("rawBinaryDecoder") || ctx.pipeline().names().contains("rawBinaryEncoder")) {
            return ProtocolNames.BINARY;
        }
        return null;
    }

    private String generateExceptionId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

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

    private void forceCloseConnection(ChannelHandlerContext ctx) {
        try {
            ctx.channel().unsafe().close(ctx.channel().voidPromise());
        } catch (Exception ignored) {
        }
    }

    private void logHandledException(ChannelHandlerContext ctx,
                                     NettyExceptionCategory category,
                                     NettyExceptionHandlingAction action,
                                     String connectionId,
                                     Throwable cause) {
        String protocol = resolveProtocolName(ctx);
        if (nettyRuntimeMetricsRecorder != null) {
            nettyRuntimeMetricsRecorder.recordException(protocol, category, action);
        }
        log.warn("Netty异常: category={}, action={}, protocol={}, connectionId={}, message={}",
                category,
                action,
                protocol,
                connectionId,
                cause.getMessage(),
                cause);
    }
}
