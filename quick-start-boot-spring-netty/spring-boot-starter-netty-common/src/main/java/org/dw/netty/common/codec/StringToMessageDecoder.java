package org.dw.netty.common.codec;

import java.util.List;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.StringMessage;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 字符串到消息对象的解码器
 * <p>
 * 将字符串转换为StringMessage对象。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class StringToMessageDecoder extends MessageToMessageDecoder<String> {

    /**
     * 解码方法
     * <p>
     * 将String解码为StringMessage对象
     *
     * @param ctx 通道处理上下文
     * @param msg 输入的String
     * @param out 输出列表，解码后的消息将被添加到这个列表
     * @throws Exception 如果解码过程中发生错误
     */
    @Override
    protected void decode(ChannelHandlerContext ctx, String msg, List<Object> out) throws Exception {
        try {
            // 获取连接ID
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            
            // 创建StringMessage对象
            StringMessage message = new StringMessage(msg);
            
            if (log.isDebugEnabled()) {
                log.debug("解码字符串消息: [连接={}, 长度={}]", 
                        connectionId, msg.length());
            }
            
            // 添加到输出列表
            out.add(message);
            
        } catch (Exception e) {
            // 记录异常并传递给下一个处理器
            log.error("字符串解码失败: [{}]", e.getMessage(), e);
            ctx.fireExceptionCaught(e);
        }
    }
} 