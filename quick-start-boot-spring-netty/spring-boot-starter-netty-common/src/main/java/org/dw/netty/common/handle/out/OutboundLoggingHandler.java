package org.dw.netty.common.handle.out;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.common.support.NettyProperties;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * 出站日志处理器
 * <p>
 * 记录出站消息的详细日志信息，包括消息类型、大小、目标地址等。
 * 可根据配置调整日志级别和详细程度。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class OutboundLoggingHandler extends ChannelOutboundHandlerAdapter {

    /**
     * 日志配置属性
     */
    private final NettyProperties.LoggingProperties loggingProperties;

    /**
     * 构造函数
     *
     * @param nettyProperties Netty配置参数
     */
    public OutboundLoggingHandler(NettyProperties nettyProperties) {
        this.loggingProperties = nettyProperties.getLogging();
    }

    /**
     * 处理出站消息
     * <p>
     * 记录出站消息的详细日志，然后将消息写入通道
     *
     * @param ctx 通道处理上下文
     * @param msg 出站消息对象
     * @param promise 通道写入操作的Promise
     */
    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        try {
            if (!loggingProperties.isEnabled()) {
                ctx.write(msg, promise);
                return;
            }

            if (!(msg instanceof Message message)) {
                ctx.write(msg, promise);
                return;
            }

            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            String messageType = message.getMessageType() == null
                    ? message.getClass().getSimpleName()
                    : message.getMessageType().getSimpleName();

            MdcUtils.withContext(ctx, () -> {
                if (log.isDebugEnabled()) {
                    log.debug("发送出站业务消息: [连接={}, 类型={}, 地址={}, messageId={}]",
                            connectionId,
                            messageType,
                            ctx.channel().remoteAddress(),
                            message.getId());
                }
            });

            promise.addListener(future -> MdcUtils.withContext(ctx, () -> {
                if (!future.isSuccess()) {
                    log.error("出站业务消息发送失败: [连接={}, 类型={}, messageId={}], 原因: {}",
                            connectionId,
                            messageType,
                            message.getId(),
                            future.cause() != null ? future.cause().getMessage() : "未知原因");
                } else if (log.isTraceEnabled()) {
                    log.trace("出站业务消息发送成功: [连接={}, 类型={}, messageId={}]",
                            connectionId,
                            messageType,
                            message.getId());
                }
            }));

            ctx.write(message, promise);
        } catch (Exception e) {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            MdcUtils.withContext(ctx, () -> log.error("出站日志处理器异常: [连接={}, 地址={}], 异常: {}",
                    connectionId,
                    ctx.channel().remoteAddress(),
                    e.getMessage(),
                    e));
            ctx.fireExceptionCaught(e);
        }
    }
}
