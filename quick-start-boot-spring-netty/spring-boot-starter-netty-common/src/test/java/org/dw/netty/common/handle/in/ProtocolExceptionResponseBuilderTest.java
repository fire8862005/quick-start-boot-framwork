package org.dw.netty.common.handle.in;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.http.FullHttpResponse;

class ProtocolExceptionResponseBuilderTest {

    private final ProtocolExceptionResponseBuilder builder = new ProtocolExceptionResponseBuilder();

    @Test
    void shouldCloseConnectionOnlyForHttpProtocol() {
        assertThat(builder.shouldCloseAfterWrite("http")).isTrue();
        assertThat(builder.shouldCloseAfterWrite("json-v1")).isFalse();
        assertThat(builder.shouldCloseAfterWrite(null)).isFalse();
    }

    @Test
    void shouldFallbackToUtf8PayloadWhenProtocolUnknown() {
        Object response = builder.buildResponse("unknown", "UNKNOWN", "unknown protocol", "ex-1", null, null);
        assertThat(response).isInstanceOf(ByteBuf.class);
        ByteBuf payload = (ByteBuf) response;
        try {
            assertThat(payload.toString(StandardCharsets.UTF_8)).contains("errorCode").contains("UNKNOWN");
        } finally {
            payload.release();
        }
    }

    @Test
    void shouldBuildHttpErrorResponse() {
        Object response = builder.buildResponse("http", "BAD_REQUEST", "bad request", "ex-2", "req-1", "LoginRequest");
        assertThat(response).isInstanceOf(FullHttpResponse.class);
        FullHttpResponse fullHttpResponse = (FullHttpResponse) response;
        try {
            assertThat(fullHttpResponse.status().code()).isEqualTo(400);
            assertThat(fullHttpResponse.content().toString(StandardCharsets.UTF_8)).contains("requestId").contains("req-1");
        } finally {
            fullHttpResponse.release();
        }
    }
}
