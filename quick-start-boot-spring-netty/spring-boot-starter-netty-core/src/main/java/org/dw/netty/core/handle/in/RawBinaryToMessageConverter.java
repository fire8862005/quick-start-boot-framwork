package org.dw.netty.core.handle.in;

import java.util.concurrent.TimeUnit;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.protocol.defaults.BuiltinProtocolMapperKeys;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Raw Binary 入站业务消息转换器。
 * <p>
 * 默认把 `byte[]` 载荷按固定 mapperKey=`payload` 交给统一协议消息映射注册表选择业务映射器。
 */
@RequiredArgsConstructor
@Slf4j
public class RawBinaryToMessageConverter extends SimpleChannelInboundHandler<byte[]> {

    private final ProtocolMessageMapperRegistry mappers;
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public RawBinaryToMessageConverter(ProtocolMessageMapperRegistry mappers) {
        this(mappers, null);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, byte[] payload) {
        long startNanos = System.nanoTime();
        if (payload == null) {
            throw new IllegalArgumentException("Raw binary payload cannot be null");
        }
        // binary 协议默认只暴露一个固定 mapperKey，具体把字节流翻成哪种业务消息完全交给 mapper 注册表决定。
        Message message = mappers.performExactlyOnce(ProtocolNames.BINARY, BuiltinProtocolMapperKeys.RAW_BINARY_PAYLOAD, payload);
        if (nettyRuntimeMetricsRecorder != null) {
            nettyRuntimeMetricsRecorder.recordInboundDecodeDuration(
                    ProtocolNames.BINARY,
                    resolveMessageType(message),
                    System.nanoTime() - startNanos,
                    TimeUnit.NANOSECONDS);
        }
        ctx.fireChannelRead(message);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withContext(ctx, () -> {
            log.error("【连接异常】raw binary 消息处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

    private String resolveMessageType(Message message) {
        // 统一优先使用显式 messageType，便于统计口径和分发口径保持一致。
        Class<? extends Message> messageType = message.getMessageType();
        return messageType == null ? message.getClass().getSimpleName() : messageType.getSimpleName();
    }
}
