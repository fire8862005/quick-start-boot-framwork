package org.dw.netty.core.handle.in;

import org.dw.netty.common.handle.AbstractTraceContextHandler;
import org.dw.netty.api.protocol.protobuf.MessageProto;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;

@ChannelHandler.Sharable
public class ProtobufTraceIdExtractor extends AbstractTraceContextHandler {

    @Override
    protected String extractOrCreateTrace(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof MessageProto.MessageEnvelope envelope) {
            String traceId = envelope.getTraceId();
            if (!traceId.isEmpty()) {
                return traceId;
            }
        }
        // 不是 MessageEnvelope 或 trace_id 为空 → 新链路
        return generateNewTraceId();
    }

}