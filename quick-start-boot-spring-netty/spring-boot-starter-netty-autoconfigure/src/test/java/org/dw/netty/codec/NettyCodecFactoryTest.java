package org.dw.netty.codec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * NettyCodecFactory 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettyCodecFactoryTest
 */
class NettyCodecFactoryTest {

    @Test
    void testCreateDefaultLengthFieldBasedFrameCodec() {
        MessageCodec codec = NettyCodecFactory.createDefaultLengthFieldBasedFrameCodec();
        
        assertNotNull(codec);
        assertEquals("LengthFieldBasedFrameCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(10, codec.getPriority());
    }

    @Test
    void testCreateDefaultDelimiterBasedFrameCodec() {
        MessageCodec codec = NettyCodecFactory.createDefaultDelimiterBasedFrameCodec();
        
        assertNotNull(codec);
        assertEquals("DelimiterBasedFrameCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(20, codec.getPriority());
    }

    @Test
    void testCreateDefaultStringCodec() {
        MessageCodec codec = NettyCodecFactory.createDefaultStringCodec();
        
        assertNotNull(codec);
        assertEquals("StringCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(50, codec.getPriority());
    }

    @Test
    void testCreateLengthFieldBasedFrameCodec() {
        MessageCodec codec = NettyCodecFactory.createLengthFieldBasedFrameCodec(
            1024 * 1024, // 1MB
            4,           // 长度字段长度
            0,           // 长度字段偏移
            0,           // 长度调整值
            4            // 跳过的字节数
        );
        
        assertNotNull(codec);
        assertEquals("LengthFieldBasedFrameCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(10, codec.getPriority());
    }

    @Test
    void testCreateDelimiterBasedFrameCodec() {
        MessageCodec codec = NettyCodecFactory.createDelimiterBasedFrameCodec(
            65535,       // 最大帧长度
            "\r\n",      // 分隔符
            java.nio.charset.StandardCharsets.UTF_8
        );
        
        assertNotNull(codec);
        assertEquals("DelimiterBasedFrameCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(20, codec.getPriority());
    }

    @Test
    void testCreateStringCodec() {
        MessageCodec codec = NettyCodecFactory.createStringCodec(
            java.nio.charset.StandardCharsets.UTF_8
        );
        
        assertNotNull(codec);
        assertEquals("StringCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(50, codec.getPriority());
    }

    @Test
    void testCreateCustomCodec() {
        NettyCodecFactory.CustomDecoder decoder = (ctx, in, out) -> {
            // 自定义解码逻辑
        };
        
        NettyCodecFactory.CustomEncoder encoder = (ctx, msg, out) -> {
            // 自定义编码逻辑
        };
        
        MessageCodec codec = NettyCodecFactory.createCustomCodec(
            "CustomTestCodec",
            30,
            decoder,
            encoder
        );
        
        assertNotNull(codec);
        assertEquals("CustomTestCodec", codec.getCodecName());
        assertEquals(MessageCodec.CodecType.CODEC, codec.getCodecType());
        assertEquals(30, codec.getPriority());
    }

    @Test
    void testGetAvailableCodecTypes() {
        String[] types = NettyCodecFactory.getAvailableCodecTypes();
        
        assertNotNull(types);
        assertEquals(4, types.length);
        
        // 验证包含所有预期的编解码器类型
        assertTrue(contains(types, "LengthFieldBasedFrameCodec"));
        assertTrue(contains(types, "DelimiterBasedFrameCodec"));
        assertTrue(contains(types, "StringCodec"));
        assertTrue(contains(types, "CustomCodec"));
    }

    @Test
    void testGetCodecConfigExample() {
        String config = NettyCodecFactory.getCodecConfigExample();
        
        assertNotNull(config);
        assertTrue(config.contains("LengthFieldBasedFrameCodec"));
        assertTrue(config.contains("DelimiterBasedFrameCodec"));
        assertTrue(config.contains("StringCodec"));
        assertTrue(config.contains("max-frame-length"));
        assertTrue(config.contains("delimiter"));
        assertTrue(config.contains("charset"));
    }

    private boolean contains(String[] array, String value) {
        for (String item : array) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }
} 