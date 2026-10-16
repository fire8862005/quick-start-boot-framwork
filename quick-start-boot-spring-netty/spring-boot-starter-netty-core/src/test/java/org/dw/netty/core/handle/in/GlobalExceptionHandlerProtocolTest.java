package org.dw.netty.core.handle.in;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.ActiveProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractBinaryProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractHttpProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractProtobufProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.http.FullHttpResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import quick.start.boot.core.exception.BusinessException;
import quick.start.boot.core.exception.ErrorCode;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.enums.CommonErrorCode;

class GlobalExceptionHandlerProtocolTest {

    @Test
    void 应返回合法Json协议错误帧() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.JSON));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.JSON);
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_ID).set("req-json-1");
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set("LoginRequest");

        channel.pipeline().fireExceptionCaught(new BusinessException(TestErrorCode.INVALID_PARAM));

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        int payloadLength = outbound.readInt();
        assertThat(payloadLength).isGreaterThan(0);
        byte[] payload = new byte[payloadLength];
        outbound.readBytes(payload);
        String response = new String(payload, StandardCharsets.UTF_8);

        assertThat(response).contains("\"errorCode\":\"INVALID_PARAM\"");
        assertThat(response).contains("\"requestId\":\"req-json-1\"");
        assertThat(response).contains("\"requestType\":\"LoginRequest\"");
        outbound.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法字符串协议错误帧() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.STRING));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.STRING);

        channel.pipeline().fireExceptionCaught(new DecoderException("bad string payload"));

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        String response = outbound.toString(StandardCharsets.UTF_8);
        assertThat(response).contains("\"errorCode\":\"DECODE_ERROR\"");
        assertThat(response).endsWith(System.lineSeparator());
        outbound.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法Http错误响应() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.HTTP));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.HTTP);

        channel.pipeline().fireExceptionCaught(new BusinessException(TestErrorCode.BAD_REQUEST));

        FullHttpResponse response = channel.readOutbound();
        assertThat(response).isNotNull();
        assertThat(response.status().code()).isEqualTo(400);
        assertThat(response.content().toString(StandardCharsets.UTF_8)).contains("\"errorCode\":\"BAD_REQUEST\"");
        response.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法Protobuf错误帧() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.PROTOBUF));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.PROTOBUF);
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_ID).set("req-pb-1");
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set("Heartbeat");

        channel.pipeline().fireExceptionCaught(new BusinessException(TestErrorCode.PB_ERROR));

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        assertThat(outbound.readByte()).isEqualTo((byte) 0x50);
        assertThat(outbound.readByte()).isEqualTo((byte) 0x42);
        int payloadLength = outbound.readInt();
        byte[] payload = new byte[payloadLength];
        outbound.readBytes(payload);

        org.dw.netty.api.protocol.protobuf.MessageProto.MessageEnvelope envelope = org.dw.netty.api.protocol.protobuf.MessageProto.MessageEnvelope
            .parseFrom(payload);
        assertThat(envelope.hasError()).isTrue();
        assertThat(envelope.getError().getCode()).isEqualTo("PB_ERROR");
        assertThat(envelope.getError().getRequestId()).isEqualTo("req-pb-1");
        assertThat(envelope.getError().getRequestType()).isEqualTo("Heartbeat");
        outbound.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法Binary错误帧() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.BINARY));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.BINARY);

        channel.pipeline().fireExceptionCaught(new BusinessException(TestErrorCode.RAW_ERROR));

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        assertThat(outbound.readByte()).isEqualTo((byte) 0xB1);
        assertThat(outbound.readByte()).isEqualTo((byte) 0xB2);
        int payloadLength = outbound.readInt();
        byte[] payload = new byte[payloadLength];
        outbound.readBytes(payload);
        String response = new String(payload, StandardCharsets.UTF_8);

        assertThat(response).contains("\"errorCode\":\"RAW_ERROR\"");
        outbound.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应记录异常指标() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        GlobalExceptionHandler handler = new GlobalExceptionHandler(activeProtocol(ProtocolNames.STRING),
                new NettyRuntimeMetricsRecorder(meterRegistry));
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.STRING);

        channel.pipeline().fireExceptionCaught(new DecoderException("bad string payload"));

        assertThat(meterRegistry.get("netty.exceptions.total")
            .tag("protocol", ProtocolNames.STRING)
            .tag("category", NettyExceptionCategory.CODEC.name())
            .tag("action", NettyExceptionHandlingAction.WRITE_PROTOCOL_ERROR.name())
            .counter()
            .count()).isEqualTo(1.0);

        channel.finishAndReleaseAll();
    }

    @Test
    void 技术异常不应按业务消息输出() {
        EmbeddedChannel channel = new EmbeddedChannel(new GlobalExceptionHandler(activeProtocol(ProtocolNames.JSON)));
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.JSON);
        channel.pipeline().fireExceptionCaught(new BaseException(CommonErrorCode.INTERNAL_ERROR, "secret-details") {
        });

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        int length = outbound.readInt();
        String response = outbound.readCharSequence(length, StandardCharsets.UTF_8).toString();
        assertThat(response).contains("SYSTEM_ERROR").doesNotContain("secret-details");
        outbound.release();
        channel.finishAndReleaseAll();
    }

    enum TestErrorCode implements ErrorCode {

        INVALID_PARAM, BAD_REQUEST, PB_ERROR, RAW_ERROR;

        @Override
        public String getCode() {
            return name();
        }

        @Override
        public String getMessage() {
            return "业务请求失败";
        }

    }

    private ActiveProtocolDefinition activeProtocol(String protocolName) {
        ProtocolDefinition definition;
        if (ProtocolNames.HTTP.equals(protocolName)) {
            definition = new AbstractHttpProtocolDefinition() {
                @Override
                protected void addProtocolSpecificInboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }
            };
        }
        else if (ProtocolNames.JSON.equals(protocolName)) {
            definition = new AbstractJsonProtocolDefinition() {
                @Override
                protected void addProtocolSpecificInboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }
            };
        }
        else if (ProtocolNames.STRING.equals(protocolName)) {
            definition = new AbstractStringProtocolDefinition() {
                @Override
                protected void addProtocolSpecificInboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }
            };
        }
        else if (ProtocolNames.PROTOBUF.equals(protocolName)) {
            definition = new AbstractProtobufProtocolDefinition() {
                @Override
                protected void addProtocolSpecificInboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }
            };
        }
        else if (ProtocolNames.BINARY.equals(protocolName)) {
            definition = new AbstractBinaryProtocolDefinition() {
                @Override
                protected void addProtocolSpecificInboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }

                @Override
                protected void addProtocolSpecificOutboundHandlers(io.netty.channel.ChannelPipeline pipeline,
                        ProtocolRuntimeContext context) {
                }
            };
        }
        else {
            throw new IllegalArgumentException("Unsupported protocol in test: " + protocolName);
        }
        return new ActiveProtocolDefinition(protocolName, java.util.List.of(definition));
    }

}
