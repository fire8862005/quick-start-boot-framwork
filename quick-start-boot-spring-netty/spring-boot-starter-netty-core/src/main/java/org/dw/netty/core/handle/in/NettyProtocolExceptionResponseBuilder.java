package org.dw.netty.core.handle.in;

import java.util.List;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.in.ProtocolErrorResponseContext;
import org.dw.netty.common.handle.in.ProtocolErrorResponseStrategy;
import org.dw.netty.common.handle.in.ProtocolExceptionResponseBuilder;
import org.dw.netty.core.message.MessageProto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class NettyProtocolExceptionResponseBuilder extends ProtocolExceptionResponseBuilder {

    public NettyProtocolExceptionResponseBuilder() {
        super(List.of(new ProtobufProtocolErrorResponseStrategy()));
    }

    private static final class ProtobufProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return ProtocolNames.PROTOBUF.equals(protocolType);
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
            MessageProto.ErrorResponse.Builder errorBuilder = MessageProto.ErrorResponse.newBuilder()
                    .setCode(context.errorCode() == null ? "" : context.errorCode())
                    .setMessage(context.errorMessage() == null ? "" : context.errorMessage())
                    .setExceptionId(context.exceptionId() == null ? "" : context.exceptionId());

            if (hasText(context.requestId())) {
                errorBuilder.setRequestId(context.requestId());
            }
            if (hasText(context.requestType())) {
                errorBuilder.setRequestType(context.requestType());
            }

            MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.newBuilder()
                    .setId(hasText(context.requestId()) ? context.requestId() : defaultText(context.exceptionId()))
                    .setTraceId(defaultText(context.exceptionId()))
                    .setTimestamp(System.currentTimeMillis())
                    .setError(errorBuilder.build())
                    .build();

            byte[] payload = envelope.toByteArray();
            ByteBuf out = Unpooled.buffer(6 + payload.length);
            out.writeByte(0x50);
            out.writeByte(0x42);
            out.writeInt(payload.length);
            out.writeBytes(payload);
            return out;
        }

        private String defaultText(String value) {
            return value == null ? "" : value;
        }

        private boolean hasText(String value) {
            return value != null && !value.isBlank();
        }
    }
}
