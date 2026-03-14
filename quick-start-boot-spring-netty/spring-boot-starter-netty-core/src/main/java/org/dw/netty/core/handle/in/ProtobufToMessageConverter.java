package org.dw.netty.core.handle.in;

import com.google.protobuf.GeneratedMessageV3;
import java.util.concurrent.TimeUnit;

import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.protocol.protobuf.generated.MessageEnvelopePayloadExtractor;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Protobuf 入站业务消息转换器。
 * <p>
 * 只负责把 `MessageEnvelope.payload` 中可业务化的负载映射为统一 `Message`。
 * `MessageEnvelope` 自身仍属于协议传输层对象；协议级错误响应直接返回 `MessageEnvelope.error`。
 */
@ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
@RequiredArgsConstructor
@Slf4j
public class ProtobufToMessageConverter 
    extends SimpleChannelInboundHandler<MessageProto.MessageEnvelope> {

    private final ProtocolMessageMapperRegistry mappers;
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public ProtobufToMessageConverter(ProtocolMessageMapperRegistry mappers) {
        this(mappers, null);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, MessageProto.MessageEnvelope envelope) {
        long startNanos = System.nanoTime();
        if (envelope == null) {
            throw new IllegalArgumentException("Envelope cannot be null");
        }
        GeneratedMessageV3 payload = MessageEnvelopePayloadExtractor.extract(envelope);
        if (payload == null) {
            String msg = "Unknown or missing payload in envelope. Envelope ID: " + envelope.getId();
            log.warn(msg);
            throw new IllegalArgumentException(msg);
        }
        Message msg = mappers.performExactlyOnce(ProtocolNames.PROTOBUF, payload.getClass().getSimpleName(), payload);
        if (nettyRuntimeMetricsRecorder != null) {
            nettyRuntimeMetricsRecorder.recordInboundDecodeDuration(
                    ProtocolNames.PROTOBUF,
                    resolveMessageType(msg),
                    System.nanoTime() - startNanos,
                    TimeUnit.NANOSECONDS);
        }
        ctx.fireChannelRead(msg);
    }

    /**
     * 异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withContext(ctx, () -> {
            log.error("【连接异常】protobuf消息处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

    private String resolveMessageType(Message message) {
        Class<? extends Message> messageType = message.getMessageType();
        return messageType == null ? message.getClass().getSimpleName() : messageType.getSimpleName();
    }
}
