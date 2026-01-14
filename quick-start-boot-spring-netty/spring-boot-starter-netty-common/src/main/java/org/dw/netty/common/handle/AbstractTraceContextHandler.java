package org.dw.netty.common.handle;

import java.security.SecureRandom;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.MdcUtils;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractTraceContextHandler extends ChannelInboundHandlerAdapter {
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        ctx.channel().attr(ChannelAttributes.TRACE_ID).set(null);
        String traceId = extractOrCreateTrace(ctx, msg);
        ctx.channel().attr(ChannelAttributes.TRACE_ID).set(traceId);
        MdcUtils.withTraceContext(ctx, () -> {
            log.debug("【消息接收】: msg={}", msg.getClass().getSimpleName());
            // 继续处理
            ctx.fireChannelRead(msg);
        });
    }

    protected String generateNewTraceId() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return bytesToHex(bytes);
    }

    private static final char[] HEX_ARRAY = "0123456789abcdef".toCharArray();
    private String bytesToHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        for (int j = 0; j < bytes.length; j++) {
            int v = bytes[j] & 0xFF;
            hexChars[j * 2] = HEX_ARRAY[v >>> 4];
            hexChars[j * 2 + 1] = HEX_ARRAY[v & 0x0F];
        }
        return new String(hexChars);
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
            log.error("【连接异常】: trace处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

    protected abstract String extractOrCreateTrace(ChannelHandlerContext ctx, Object msg);
}