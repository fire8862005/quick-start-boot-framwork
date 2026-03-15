package org.dw.netty.common.codec;

import java.util.List;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.metrics.NettyMetricsRecorder;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.json.NettyMessageJsonSubtypeConfiguration;
import org.dw.netty.common.support.MdcUtils;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.MessageToMessageDecoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 将 JSON 字节流（ByteBuf）解码为具体的消息（Message）对象
 * <p>
 * 这是特定于 JSON 协议的入站处理器。它位于 {@link LengthFieldBasedFrameDecoder} 之后。
 * <p>
 * 由于 ObjectMapper 已通过 {@link NettyMessageJsonSubtypeConfiguration} 补充了 Message 多态子类型注册，
 * 此解码器无需任何复杂的逻辑。它只需简单地调用 {@code objectMapper.readValue} 并指定基类 {@link Message}，
 * Jackson 会自动根据 JSON 中的 "messageType" 字段来实例化正确的子类。
 *
 * @author praying
 * @date 2024/03/22
 */
@Slf4j
@RequiredArgsConstructor
@Sharable
public class JsonToMessageDecoder extends MessageToMessageDecoder<String> {

    private final ObjectMapper objectMapper;
    private final NettyMetricsRecorder nettyRuntimeMetricsRecorder;

    public JsonToMessageDecoder(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, String in, List<Object> out) throws Exception {
        long startNanos = System.nanoTime();
        // ByteBufInputStream 是一个零拷贝的 InputStream
        // InputStream inputStream = new ByteBufInputStream(in);
        // Message message = objectMapper.readValue(inputStream, Message.class);
        // out.add(message);
        log.debug("【解码器】收到原始JSON字符串: {}", in);
        Message message = objectMapper.readValue(in, Message.class);
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        log.debug("【解码器】成功解析为Message: [连接={}, 类型={}, 消息ID={},]",
                connectionId, message.getMessageType().getSimpleName(), message.getId());
        if (nettyRuntimeMetricsRecorder != null) {
            nettyRuntimeMetricsRecorder.recordInboundDecodeDuration(
                    ProtocolNames.JSON,
                    resolveMessageType(message),
                    System.nanoTime() - startNanos,
                    TimeUnit.NANOSECONDS);
        }
        out.add(message);
    }

    /**
     * 异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【解码器异常】: JSON解码为消息对象失败: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

    private String resolveMessageType(Message message) {
        Class<? extends Message> messageType = message.getMessageType();
        return messageType == null ? message.getClass().getSimpleName() : messageType.getSimpleName();
    }
} 
