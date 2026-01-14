package org.dw.netty.common.codec;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 消息对象到字符串的编码器
 * <p>
 * 将StringMessage对象编码为String。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class MessageToStringEncoder extends MessageToMessageEncoder<Message> {

    private final ObjectMapper objectMapper;

    /**
     * 默认构造函数，使用完整序列化模式
     */
    public MessageToStringEncoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 编码方法
     * <p>
     * 将指定基类 {@link Message}对象编码为String
     *
     * @param ctx 通道处理上下文
     * @param msg 输入的Message对象
     * @param out 输出列表，编码后的String将被添加到这个列表
     * @throws Exception 如果编码过程中发生错误
     */
    @Override
    protected void encode(ChannelHandlerContext ctx, Message msg, List<Object> out) throws Exception {

        // 获取连接ID
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        // 获取消息内容
        String result = objectMapper.writeValueAsString(msg);
        if (log.isDebugEnabled()) {
            log.debug("完整序列化消息: [连接={}, 消息ID={}, 类型={}]",
                    connectionId, msg.getId(), msg.getMessageType().getSimpleName());
        }
        // 添加到输出列表
        out.add(result);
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
            log.error("【编码器异常】: 字符串编码失败: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
}