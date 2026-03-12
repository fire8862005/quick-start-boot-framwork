package org.dw.netty.core.handle.in;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.message.MessageProto;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.http.FullHttpResponse;
import quick.start.boot.core.exception.BaseException;

/**
 * `GlobalExceptionHandler` 协议级错误响应测试。
 */
class GlobalExceptionHandlerProtocolTest {

    private final GlobalExceptionHandler globalExceptionHandler =
            new GlobalExceptionHandler(new NettyProtocolExceptionResponseBuilder());

    @Test
    void 应返回合法Json协议错误帧() {
        EmbeddedChannel channel = new EmbeddedChannel(globalExceptionHandler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.JSON_V1);
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_ID).set("req-json-1");
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set("LoginRequest");

        channel.pipeline().fireExceptionCaught(new BaseException("INVALID_PARAM", "参数错误"));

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
        EmbeddedChannel channel = new EmbeddedChannel(globalExceptionHandler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.STRING_V1);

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
        EmbeddedChannel channel = new EmbeddedChannel(globalExceptionHandler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.HTTP);

        channel.pipeline().fireExceptionCaught(new BaseException("BAD_REQUEST", "非法请求"));

        FullHttpResponse response = channel.readOutbound();
        assertThat(response).isNotNull();
        assertThat(response.status().code()).isEqualTo(400);
        assertThat(response.content().toString(StandardCharsets.UTF_8)).contains("\"errorCode\":\"BAD_REQUEST\"");
        response.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法Protobuf错误帧() throws Exception {
        EmbeddedChannel channel = new EmbeddedChannel(globalExceptionHandler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.PROTOBUF);
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_ID).set("req-pb-1");
        channel.attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set("Heartbeat");

        channel.pipeline().fireExceptionCaught(new BaseException("PB_ERROR", "protobuf业务异常"));

        ByteBuf outbound = channel.readOutbound();
        assertThat(outbound).isNotNull();
        assertThat(outbound.readByte()).isEqualTo((byte) 0x50);
        assertThat(outbound.readByte()).isEqualTo((byte) 0x42);
        int payloadLength = outbound.readInt();
        byte[] payload = new byte[payloadLength];
        outbound.readBytes(payload);

        MessageProto.MessageEnvelope envelope = MessageProto.MessageEnvelope.parseFrom(payload);
        assertThat(envelope.hasError()).isTrue();
        assertThat(envelope.getError().getCode()).isEqualTo("PB_ERROR");
        assertThat(envelope.getError().getRequestId()).isEqualTo("req-pb-1");
        assertThat(envelope.getError().getRequestType()).isEqualTo("Heartbeat");
        outbound.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void 应返回合法RawBinary错误帧() {
        EmbeddedChannel channel = new EmbeddedChannel(globalExceptionHandler);
        channel.attr(ChannelAttributes.PROTOCOL_TYPE).set(ProtocolNames.RAW_BINARY);

        channel.pipeline().fireExceptionCaught(new BaseException("RAW_ERROR", "二进制协议错误"));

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
}
