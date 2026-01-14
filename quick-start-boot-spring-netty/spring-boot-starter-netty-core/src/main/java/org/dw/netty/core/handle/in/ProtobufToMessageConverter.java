package org.dw.netty.core.handle.in;

import com.google.protobuf.GeneratedMessageV3;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.message.generated.MessageEnvelopePayloadExtractor;
import org.dw.netty.core.protocol.support.MessageMapperContainer;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProtobufToMessageConverter 
    extends SimpleChannelInboundHandler<MessageProto.MessageEnvelope> {

    private final MessageMapperContainer<GeneratedMessageV3, Message> mappers;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, MessageProto.MessageEnvelope envelope) {
        if (envelope == null) {
            throw new IllegalArgumentException("Envelope cannot be null");
        }
        GeneratedMessageV3 payload = MessageEnvelopePayloadExtractor.extract(envelope);
        if (payload == null) {
            String msg = "Unknown or missing payload in envelope. Envelope ID: " + envelope.getId();
            log.warn(msg);
            throw new IllegalArgumentException(msg);
        }
        Message msg =mappers.performExactlyOnce(payload.getClass().getSimpleName(), payload);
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
}