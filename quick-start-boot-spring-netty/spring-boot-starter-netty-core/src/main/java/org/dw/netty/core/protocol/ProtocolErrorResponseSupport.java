package org.dw.netty.core.protocol;

import java.nio.charset.StandardCharsets;

import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.api.protocol.protobuf.MessageProto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;

/**
 * 协议错误响应辅助工具。
 */
public final class ProtocolErrorResponseSupport {

    private ProtocolErrorResponseSupport() {
    }

    public static FullHttpResponse buildHttpResponse(ProtocolErrorContext context) {
        String responseBody = buildErrorJson(context);
        byte[] contentBytes = responseBody.getBytes(StandardCharsets.UTF_8);
        ByteBuf content = Unpooled.wrappedBuffer(contentBytes);
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                resolveHttpStatus(context.errorCode()),
                content);
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, contentBytes.length);
        return response;
    }

    public static ByteBuf buildJsonFrame(ProtocolErrorContext context) {
        return buildLengthPrefixedUtf8(buildErrorJson(context));
    }

    public static ByteBuf buildStringFrame(ProtocolErrorContext context) {
        String responseBody = buildErrorJson(context) + System.lineSeparator();
        return Unpooled.copiedBuffer(responseBody, StandardCharsets.UTF_8);
    }

    public static ByteBuf buildRawBinaryFrame(ProtocolErrorContext context) {
        byte[] payload = buildErrorJson(context).getBytes(StandardCharsets.UTF_8);
        ByteBuf out = Unpooled.buffer(6 + payload.length);
        out.writeByte(0xB1);
        out.writeByte(0xB2);
        out.writeInt(payload.length);
        out.writeBytes(payload);
        return out;
    }

    public static ByteBuf buildProtobufFrame(ProtocolErrorContext context) {
        MessageProto.ErrorResponse.Builder errorBuilder = MessageProto.ErrorResponse.newBuilder()
                .setCode(defaultText(context.errorCode()))
                .setMessage(defaultText(context.errorMessage()))
                .setExceptionId(defaultText(context.exceptionId()));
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

    public static String buildErrorJson(ProtocolErrorContext context) {
        StringBuilder builder = new StringBuilder();
        builder.append('{')
                .append("\"messageType\":\"error\",")
                .append("\"timestamp\":").append(System.currentTimeMillis()).append(',')
                .append("\"errorCode\":\"").append(escapeJson(context.errorCode())).append("\",")
                .append("\"message\":\"").append(escapeJson(context.errorMessage())).append("\",")
                .append("\"exceptionId\":\"").append(escapeJson(context.exceptionId())).append('"');
        if (hasText(context.requestId())) {
            builder.append(',').append("\"requestId\":\"").append(escapeJson(context.requestId())).append('"');
        }
        if (hasText(context.requestType())) {
            builder.append(',').append("\"requestType\":\"").append(escapeJson(context.requestType())).append('"');
        }
        builder.append('}');
        return builder.toString();
    }

    public static ByteBuf buildLengthPrefixedUtf8(String content) {
        byte[] payload = content.getBytes(StandardCharsets.UTF_8);
        ByteBuf out = Unpooled.buffer(4 + payload.length);
        out.writeInt(payload.length);
        out.writeBytes(payload);
        return out;
    }

    public static HttpResponseStatus resolveHttpStatus(String errorCode) {
        if ("SYSTEM_ERROR".equals(errorCode) || "ENCODE_ERROR".equals(errorCode)) {
            return HttpResponseStatus.INTERNAL_SERVER_ERROR;
        }
        return HttpResponseStatus.BAD_REQUEST;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String defaultText(String value) {
        return value == null ? "" : value;
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
    }
}
