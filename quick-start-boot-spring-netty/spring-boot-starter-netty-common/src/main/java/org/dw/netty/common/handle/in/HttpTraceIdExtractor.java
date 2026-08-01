package org.dw.netty.common.handle.in;

import org.dw.netty.common.handle.AbstractTraceContextHandler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;

@ChannelHandler.Sharable
public class HttpTraceIdExtractor extends AbstractTraceContextHandler {

    @Override
    protected String extractOrCreateTrace(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof FullHttpRequest request) {
            // 1. 优先 W3C traceparent（标准）
            String traceId = extractFromTraceParent(request.headers().get("traceparent"));

            // 2. 兼容自定义 X-Trace-Id
            if (traceId == null) {
                traceId = request.headers().get("X-Trace-Id");
            }

            // 3. 兜底生成
            if (traceId == null || traceId.isEmpty()) {
                traceId = super.generateNewTraceId();
            }

            return traceId;
        }
        throw new IllegalStateException("Expected FullHttpRequest, but got: " + msg.getClass());
    }

    private String extractFromTraceParent(String traceParent) {
        if (traceParent == null || !traceParent.startsWith("00-"))
            return null;
        String[] parts = traceParent.split("-");
        return parts.length >= 2 ? parts[1] : null; // W3C:
                                                    // 00-{trace-id}-{parent-id}-{flags}
    }

}