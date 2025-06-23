package org.dw.netty.common.handle;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.NettyProperties;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.traffic.ChannelTrafficShapingHandler;
import lombok.extern.slf4j.Slf4j;

/**
 * 流量控制处理器
 * <p>
 * 基于Netty的流量整形功能，对入站和出站数据进行限速。
 * 这可以防止系统过载、保护资源，并提供平滑的服务质量。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class ThrottleHandler extends ChannelDuplexHandler {

    /**
     * 流量控制配置
     */
    private final NettyProperties.ThrottleProperties throttleProperties;

    /**
     * 构造函数
     *
     * @param nettyProperties Netty配置参数
     */
    public ThrottleHandler(NettyProperties nettyProperties) {
        this.throttleProperties = nettyProperties.getThrottle();
    }

    /**
     * 当通道激活（连接建立）时被调用
     * <p>
     * 在这里为每个通道创建独立的流量整形处理器
     *
     * @param ctx 通道处理上下文
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        if (throttleProperties.isEnabled()) {
            // 创建通道级别的流量整形处理器，限制读写速率
            ChannelTrafficShapingHandler trafficHandler = new ChannelTrafficShapingHandler(
                    throttleProperties.getReadLimit(),   // 读取限制（字节/秒）
                    throttleProperties.getWriteLimit(),  // 写入限制（字节/秒）
                    1000,  // 检查间隔（毫秒）
                    1000); // 最大时间（毫秒）
            
            // 添加到管道中
            ctx.pipeline().addBefore(ctx.name(), "trafficShaping", trafficHandler);
            
            // 获取连接ID
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            
            log.debug("已对连接 {} 应用流量控制: 读取限制={} bytes/s, 写入限制={} bytes/s",
                    connectionId,
                    throttleProperties.getReadLimit(),
                    throttleProperties.getWriteLimit());
        }
        
        // 继续处理管道中的下一个处理器
        ctx.fireChannelActive();
    }

    /**
     * 通道读取事件处理（入站）
     *
     * @param ctx 通道处理上下文
     * @param msg 入站消息对象
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        // 直接传递给下一个处理器，实际限速由TrafficShapingHandler完成
        ctx.fireChannelRead(msg);
    }

    /**
     * 通道写入事件处理（出站）
     *
     * @param ctx 通道处理上下文
     * @param msg 出站消息对象
     * @param promise 通道写入操作的Promise
     */
    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        // 直接传递给下一个处理器，实际限速由TrafficShapingHandler完成
        ctx.write(msg, promise);
    }

    /**
     * 异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("流量控制处理器异常: {}", cause.getMessage(), cause);
        ctx.fireExceptionCaught(cause);
    }
} 