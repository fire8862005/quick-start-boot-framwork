package org.dw.netty.common.handle.in;


import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.common.support.NettyProperties;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.CharsetUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * 健康检查处理器
 * <p>
 * 处理HTTP健康检查请求，提供系统运行状态信息。
 * 这对于负载均衡器、监控系统和容器编排平台（如K8s）非常重要。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class HealthCheckHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    /**
     * 健康检查配置
     */
    private final NettyProperties nettyProperties;

    /**
     * 健康检查路径
     */
    private final String healthCheckPath;

    /**
     * 构造函数
     *
     * @param nettyProperties Netty配置参数
     */
    public HealthCheckHandler(NettyProperties nettyProperties) {
        this.nettyProperties = nettyProperties;
        this.healthCheckPath = nettyProperties.getHealthCheckPath();
        log.info("HTTP健康检查处理器初始化，健康检查路径: {}", healthCheckPath);
    }

    /**
     * 处理HTTP请求
     * <p>
     * 检查是否为健康检查请求，如果是则响应，否则传递给下一个处理器
     *
     * @param ctx 通道处理上下文
     * @param msg HTTP请求
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest msg) {
        // 如果健康检查功能未启用或消息不是HTTP请求，则传递给下一个处理器
        if (!nettyProperties.isHealthCheckEnabled()) {
            log.debug("非HTTP请求或健康检查未启用，跳过处理");
            ctx.fireChannelRead(msg);
            return;
        }

        // 处理HTTP请求
        log.info("收到HTTP请求: 方法={}, URI={}", msg.method(), msg.uri());
        // 检查是否为健康检查请求
        if (isHealthCheckRequest(msg)) {
            // 记录健康检查请求
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            log.debug("接收到HTTP健康检查请求: [连接={}, 路径={}]", connectionId, msg.uri());

            // 处理健康检查请求
            handleHealthCheck(ctx, msg);
            return;
        }

        // 不是健康检查请求，继续处理
        ctx.fireChannelRead(msg.retain());
    }

    /**
     * 检查是否为健康检查请求
     *
     * @param request HTTP请求
     * @return 如果是健康检查请求返回true
     */
    private boolean isHealthCheckRequest(FullHttpRequest request) {
        String uri = request.uri();

        // 检查请求路径
        boolean isHealthCheckPath = uri.equals(healthCheckPath) ||
                uri.equals(healthCheckPath + "/");

        // 只处理GET请求
        return isHealthCheckPath && request.method() == HttpMethod.GET;
    }

    /**
     * 处理健康检查请求
     *
     * @param ctx 通道处理上下文
     * @param request HTTP请求
     */
    private void handleHealthCheck(ChannelHandlerContext ctx, FullHttpRequest request) {
        // 构建健康状态信息
        String healthStatus = buildHealthStatus();
        ByteBuf content = Unpooled.copiedBuffer(healthStatus, CharsetUtil.UTF_8);

        // 创建HTTP响应
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                HttpResponseStatus.OK,
                content);

        // 设置响应头
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json");
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, content.readableBytes());

        // 处理Keep-Alive
        boolean keepAlive = HttpUtil.isKeepAlive(request);
        if (keepAlive) {
            response.headers().set(HttpHeaderNames.CONNECTION, "keep-alive");
            // 发送响应并不关闭连接
            ctx.writeAndFlush(response);
        } else {
            // 发送响应后关闭连接
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }

        log.debug("响应HTTP健康检查请求: [路径={}, 状态=200 OK]", request.uri());
    }

    /**
     * 构建健康状态信息
     * <p>
     * 这里可以添加更多系统状态信息，如内存使用、连接数等
     *
     * @return 健康状态JSON字符串
     */
    private String buildHealthStatus() {
        return "{\"status\":\"UP\", \"timestamp\":" + System.currentTimeMillis() + "}";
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
            log.error("【连接异常】: 健康检查处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
} 