package org.dw.netty.common.handle.in;


import org.dw.netty.common.support.MdcUtils;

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
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.CharsetUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * HTTP管理处理器
 * <p>
 * 处理除健康检查外的 HTTP 管理请求。
 * 当前 HTTP 协议仅用于管理/探活，不进入统一业务消息模型。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Sharable
public class HttpServerHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    /**
     * 构造函数
     *
     */
    public HttpServerHandler() {
    }

    /**
     * 处理HTTP请求
     * <p>
     * 检查是否为HTTP请求，如果是则响应，否则传递给下一个处理器
     *
     * @param ctx 通道处理上下文
     * @param msg HTTP请求
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest msg) {
        // 处理HTTP管理请求
        log.info("收到HTTP管理请求: 方法={}, URI={}", msg.method(), msg.uri());
        buildResponse(ctx, msg);
    }

    /**
     * 构建Http响应
     *
     * @param ctx 通道处理上下文
     * @param request HTTP请求
     */
    private void buildResponse(ChannelHandlerContext ctx, FullHttpRequest request) {
        // 构建管理响应信息
        String responseContent = buildResponseContent(request.uri());
        ByteBuf content = Unpooled.copiedBuffer(responseContent, CharsetUtil.UTF_8);

        // 创建HTTP响应
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                HttpResponseStatus.NOT_FOUND,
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

        log.debug("响应HTTP管理请求: [路径={}, 状态=404 NOT_FOUND]", request.uri());
    }

    /**
     * 构建管理响应信息
     *
     * @param uri 请求路径
     * @return 管理响应 JSON 字符串
     */
    private String buildResponseContent(String uri) {
        return String.format(
                "{\"code\":404,\"message\":\"HTTP协议当前仅用于管理/探活，请使用 /health 或其他专用入口\",\"path\":\"%s\"}",
                uri);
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
            log.error("【连接异常】: HTTP请求处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
} 