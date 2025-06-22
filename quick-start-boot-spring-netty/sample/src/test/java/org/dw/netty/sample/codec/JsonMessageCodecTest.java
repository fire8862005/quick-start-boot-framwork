package org.dw.netty.sample.codec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.dw.netty.codec.MessageCodec;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * JsonMessageCodec 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description JsonMessageCodecTest
 */
class JsonMessageCodecTest {

    private JsonMessageCodec jsonMessageCodec;
    private EmbeddedChannel channel;

    @BeforeEach
    void setUp() {
        jsonMessageCodec = new JsonMessageCodec();
        channel = new EmbeddedChannel();
    }

    @Test
    void testCodecName() {
        assertEquals("JsonMessageCodec", jsonMessageCodec.getCodecName());
    }

    @Test
    void testCodecType() {
        assertEquals(MessageCodec.CodecType.CODEC, jsonMessageCodec.getCodecType());
    }

    @Test
    void testPriority() {
        assertEquals(100, jsonMessageCodec.getPriority());
    }

    @Test
    void testEncodeAndDecodeChatMessage() throws Exception {
        // 创建测试消息
        ChatMessage chatMessage = new ChatMessage();
        chatMessage.setContent("Hello, World!");
        chatMessage.setUsername("user1");
        chatMessage.setTargetUser("user2");
        chatMessage.setType("private");

        // 编码消息
        ByteBuf out = Unpooled.buffer();
        jsonMessageCodec.encode(channel.pipeline().firstContext(), chatMessage, out);

        // 验证编码结果
        assertTrue(out.readableBytes() > 0);
        
        // 解码消息
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), out, outList);

        // 验证解码结果
        assertEquals(1, outList.size());
        assertTrue(outList.get(0) instanceof ChatMessage);
        
        ChatMessage decodedMessage = (ChatMessage) outList.get(0);
        assertEquals(chatMessage.getContent(), decodedMessage.getContent());
        assertEquals(chatMessage.getUsername(), decodedMessage.getUsername());
        assertEquals(chatMessage.getTargetUser(), decodedMessage.getTargetUser());
        assertEquals(chatMessage.getType(), decodedMessage.getType());
    }

    @Test
    void testEncodeAndDecodeHeartbeatMessage() throws Exception {
        // 创建测试消息
        HeartbeatMessage heartbeatMessage = new HeartbeatMessage();
        heartbeatMessage.setClientId("client123");
        heartbeatMessage.setStatus("alive");
        heartbeatMessage.setVersion("1.0.0");

        // 编码消息
        ByteBuf out = Unpooled.buffer();
        jsonMessageCodec.encode(channel.pipeline().firstContext(), heartbeatMessage, out);

        // 验证编码结果
        assertTrue(out.readableBytes() > 0);
        
        // 解码消息
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), out, outList);

        // 验证解码结果
        assertEquals(1, outList.size());
        assertTrue(outList.get(0) instanceof HeartbeatMessage);
        
        HeartbeatMessage decodedMessage = (HeartbeatMessage) outList.get(0);
        assertEquals(heartbeatMessage.getClientId(), decodedMessage.getClientId());
        assertEquals(heartbeatMessage.getStatus(), decodedMessage.getStatus());
        assertEquals(heartbeatMessage.getVersion(), decodedMessage.getVersion());
    }

    @Test
    void testEncodeAndDecodeLoginMessage() throws Exception {
        // 创建测试消息
        LoginMessage loginMessage = new LoginMessage();
        loginMessage.setUsername("testuser");
        loginMessage.setPassword("testpass");
        loginMessage.setClientType("web");
        loginMessage.setClientVersion("1.0.0");

        // 编码消息
        ByteBuf out = Unpooled.buffer();
        jsonMessageCodec.encode(channel.pipeline().firstContext(), loginMessage, out);

        // 验证编码结果
        assertTrue(out.readableBytes() > 0);
        
        // 解码消息
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), out, outList);

        // 验证解码结果
        assertEquals(1, outList.size());
        assertTrue(outList.get(0) instanceof LoginMessage);
        
        LoginMessage decodedMessage = (LoginMessage) outList.get(0);
        assertEquals(loginMessage.getUsername(), decodedMessage.getUsername());
        assertEquals(loginMessage.getPassword(), decodedMessage.getPassword());
        assertEquals(loginMessage.getClientType(), decodedMessage.getClientType());
        assertEquals(loginMessage.getClientVersion(), decodedMessage.getClientVersion());
    }

    @Test
    void testEncodeAndDecodeResponseMessage() throws Exception {
        // 创建测试消息
        ResponseMessage responseMessage = new ResponseMessage();
        responseMessage.setCode(200);
        responseMessage.setMessage("Success");
        responseMessage.setData("{\"userId\":\"123\"}");
        responseMessage.setOriginalMessageId("msg123");

        // 编码消息
        ByteBuf out = Unpooled.buffer();
        jsonMessageCodec.encode(channel.pipeline().firstContext(), responseMessage, out);

        // 验证编码结果
        assertTrue(out.readableBytes() > 0);
        
        // 解码消息
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), out, outList);

        // 验证解码结果
        assertEquals(1, outList.size());
        assertTrue(outList.get(0) instanceof ResponseMessage);
        
        ResponseMessage decodedMessage = (ResponseMessage) outList.get(0);
        assertEquals(responseMessage.getCode(), decodedMessage.getCode());
        assertEquals(responseMessage.getMessage(), decodedMessage.getMessage());
        assertEquals(responseMessage.getData(), decodedMessage.getData());
        assertEquals(responseMessage.getOriginalMessageId(), decodedMessage.getOriginalMessageId());
    }

    @Test
    void testSupportsDecode() {
        assertTrue(jsonMessageCodec.supportsDecode(ChatMessage.class));
        assertTrue(jsonMessageCodec.supportsDecode(HeartbeatMessage.class));
        assertTrue(jsonMessageCodec.supportsDecode(LoginMessage.class));
        assertTrue(jsonMessageCodec.supportsDecode(ResponseMessage.class));
    }

    @Test
    void testSupportsEncode() {
        assertTrue(jsonMessageCodec.supportsEncode(ChatMessage.class));
        assertTrue(jsonMessageCodec.supportsEncode(HeartbeatMessage.class));
        assertTrue(jsonMessageCodec.supportsEncode(LoginMessage.class));
        assertTrue(jsonMessageCodec.supportsEncode(ResponseMessage.class));
    }

    @Test
    void testDecodeIncompleteMessage() throws Exception {
        // 创建不完整的消息（只有长度，没有内容）
        ByteBuf in = Unpooled.buffer();
        in.writeInt(100); // 写入长度，但不写入内容
        
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), in, outList);
        
        // 应该没有解码出任何消息
        assertEquals(0, outList.size());
    }

    @Test
    void testDecodeEmptyBuffer() throws Exception {
        // 创建空的缓冲区
        ByteBuf in = Unpooled.buffer();
        
        List<Object> outList = new java.util.ArrayList<>();
        jsonMessageCodec.decode(channel.pipeline().firstContext(), in, outList);
        
        // 应该没有解码出任何消息
        assertEquals(0, outList.size());
    }

    @Test
    void testDecodeInvalidJson() throws Exception {
        // 创建无效的JSON消息
        ByteBuf in = Unpooled.buffer();
        String invalidJson = "{\"invalid\": json}";
        byte[] jsonBytes = invalidJson.getBytes(StandardCharsets.UTF_8);
        in.writeInt(jsonBytes.length);
        in.writeBytes(jsonBytes);
        
        List<Object> outList = new java.util.ArrayList<>();
        
        // 应该抛出异常
        assertThrows(Exception.class, () -> {
            jsonMessageCodec.decode(channel.pipeline().firstContext(), in, outList);
        });
    }

    @Test
    void testDecodeUnknownMessageType() throws Exception {
        // 创建未知消息类型的JSON
        ByteBuf in = Unpooled.buffer();
        String jsonWithUnknownType = "{\"messageType\":\"unknown\",\"content\":\"test\"}";
        byte[] jsonBytes = jsonWithUnknownType.getBytes(StandardCharsets.UTF_8);
        in.writeInt(jsonBytes.length);
        in.writeBytes(jsonBytes);
        
        List<Object> outList = new java.util.ArrayList<>();
        
        // 应该抛出异常
        assertThrows(Exception.class, () -> {
            jsonMessageCodec.decode(channel.pipeline().firstContext(), in, outList);
        });
    }
} 