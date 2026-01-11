package org.dw.netty.common.handle.in;


import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.NettyProperties;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

/**
 * 入站日志处理器
 * <p>
 * 记录入站消息的详细日志信息，包括消息类型、大小、时间戳等。
 * 可根据配置调整日志级别和详细程度。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class InboundLoggingHandler extends ChannelInboundHandlerAdapter {

    /**
     * 日志配置属性
     */
    private final NettyProperties.LoggingProperties loggingProperties;

    /**
     * 构造函数
     *
     * @param nettyProperties Netty配置参数
     */
    public InboundLoggingHandler(NettyProperties nettyProperties) {
        this.loggingProperties = nettyProperties.getLogging();
    }

    /**
     * 处理入站消息
     * <p>
     * 记录入站消息的详细日志，然后将消息传递给下一个处理器
     *
     * @param ctx 通道处理上下文
     * @param msg 入站消息对象
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        // 获取连接ID
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        try {
            if (!loggingProperties.isEnabled()) {
                // 如果日志功能禁用，直接传递消息
                ctx.fireChannelRead(msg);
                return;
            }
            // 记录消息信息
            if (log.isDebugEnabled()) {
                log.debug("接收到入站消息: [连接={}, 类型={}, 地址={}]",
                        connectionId,
                        msg.getClass().getSimpleName(),
                        ctx.channel().remoteAddress());
            }
            // 继续处理管道中的下一个处理器
            ctx.fireChannelRead(msg);
        } catch (Exception e){
            log.error("入站日志处理器异常: [连接={}, 地址={}], 异常: {}",
                    connectionId,
                    ctx.channel().remoteAddress(),
                    e.getMessage(),
                    e);
            // 继续处理管道中的下一个处理器
            ctx.fireExceptionCaught(e);
        }
    }
} 