package org.dw.netty.common.codec;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.message.Message;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 将 Message 对象序列化为 JSON 字节流
 * <p>
 * 这是特定于 JSON 协议的出站处理器。它位于 {@link io.netty.handler.codec.LengthFieldPrepender} 之前。
 * 它使用 {@link ObjectMapper} 将 {@link Message} 对象转换为 JSON 格式的字节数组，
 * 并将结果写入到 {@link ByteBuf} 中，以便后续的处理器可以对其进行长度编码和网络传输。
 *
 * @author praying
 * @date 2024/03/22
 */
@Slf4j
@RequiredArgsConstructor
@ChannelHandler.Sharable
public class MessageToJsonEncoder extends MessageToByteEncoder<Message> {

    private final ObjectMapper objectMapper;

    @Override
    protected void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        byte[] bytes = objectMapper.writeValueAsBytes(msg);
        out.writeBytes(bytes);
    }
} 