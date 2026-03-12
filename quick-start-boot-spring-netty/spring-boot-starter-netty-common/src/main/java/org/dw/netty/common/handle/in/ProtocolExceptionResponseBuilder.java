package org.dw.netty.common.handle.in;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.dw.netty.common.constant.ProtocolNames;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;

public class ProtocolExceptionResponseBuilder {

    private final List<ProtocolErrorResponseStrategy> strategies;

    public ProtocolExceptionResponseBuilder() {
        this(List.of());
    }

    protected ProtocolExceptionResponseBuilder(List<ProtocolErrorResponseStrategy> extensionStrategies) {
        List<ProtocolErrorResponseStrategy> orderedStrategies = new ArrayList<>();
        if (extensionStrategies != null && !extensionStrategies.isEmpty()) {
            orderedStrategies.addAll(extensionStrategies);
        }
        orderedStrategies.add(new HttpProtocolErrorResponseStrategy());
        orderedStrategies.add(new JsonProtocolErrorResponseStrategy());
        orderedStrategies.add(new StringProtocolErrorResponseStrategy());
        orderedStrategies.add(new RawBinaryProtocolErrorResponseStrategy());
        orderedStrategies.add(new FallbackProtocolErrorResponseStrategy());
        this.strategies = List.copyOf(orderedStrategies);
    }

    public Object buildResponse(
            String protocolType,
            String errorCode,
            String errorMessage,
            String exceptionId,
            String requestId,
            String requestType) {
        ProtocolErrorResponseContext context = new ProtocolErrorResponseContext(
                protocolType,
                errorCode,
                errorMessage,
                exceptionId,
                requestId,
                requestType);
        return resolveStrategy(protocolType).build(context);
    }

    public boolean shouldCloseAfterWrite(String protocolType) {
        return resolveStrategy(protocolType).shouldCloseAfterWrite();
    }

    private ProtocolErrorResponseStrategy resolveStrategy(String protocolType) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(protocolType))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No protocol error response strategy available"));
    }

    private static final class HttpProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return ProtocolNames.HTTP.equals(protocolType);
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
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

        @Override
        public boolean shouldCloseAfterWrite() {
            return true;
        }
    }

    private static final class JsonProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return ProtocolNames.JSON_V1.equals(protocolType);
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
            return buildLengthPrefixedUtf8(buildErrorJson(context));
        }
    }

    private static final class StringProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return ProtocolNames.STRING_V1.equals(protocolType);
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
            String responseBody = buildErrorJson(context) + System.lineSeparator();
            return Unpooled.copiedBuffer(responseBody, StandardCharsets.UTF_8);
        }
    }

    private static final class RawBinaryProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return ProtocolNames.RAW_BINARY.equals(protocolType);
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
            byte[] payload = buildErrorJson(context).getBytes(StandardCharsets.UTF_8);
            return buildRawBinaryFrame(payload);
        }
    }

    private static final class FallbackProtocolErrorResponseStrategy implements ProtocolErrorResponseStrategy {

        @Override
        public boolean supports(String protocolType) {
            return true;
        }

        @Override
        public Object build(ProtocolErrorResponseContext context) {
            return Unpooled.copiedBuffer(buildErrorJson(context), StandardCharsets.UTF_8);
        }
    }

    protected static String buildErrorJson(ProtocolErrorResponseContext context) {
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

    protected static ByteBuf buildLengthPrefixedUtf8(String content) {
        byte[] payload = content.getBytes(StandardCharsets.UTF_8);
        ByteBuf out = Unpooled.buffer(4 + payload.length);
        out.writeInt(payload.length);
        out.writeBytes(payload);
        return out;
    }

    protected static ByteBuf buildRawBinaryFrame(byte[] payload) {
        ByteBuf out = Unpooled.buffer(6 + payload.length);
        out.writeByte(0xB1);
        out.writeByte(0xB2);
        out.writeInt(payload.length);
        out.writeBytes(payload);
        return out;
    }

    protected static HttpResponseStatus resolveHttpStatus(String errorCode) {
        if ("SYSTEM_ERROR".equals(errorCode) || "ENCODE_ERROR".equals(errorCode)) {
            return HttpResponseStatus.INTERNAL_SERVER_ERROR;
        }
        return HttpResponseStatus.BAD_REQUEST;
    }

    protected static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
    }

    protected static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
