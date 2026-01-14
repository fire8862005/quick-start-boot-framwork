package org.dw.netty.common.handle.in;

import org.dw.netty.common.handle.AbstractTraceContextHandler;
import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;

@ChannelHandler.Sharable
public class JsonTraceIdExtractor extends AbstractTraceContextHandler {

    @Override
    protected String extractOrCreateTrace(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof Message message) {
            // 1. 优先 W3C traceparent（标准）
            String traceId = message.getTraceId();

            // 2. 兜底生成
            if (traceId == null || traceId.isEmpty()) {
                traceId = super.generateNewTraceId();
            }

            return traceId;
        }
        throw new IllegalStateException("Expected Message, but got: " + msg.getClass());
    }
}