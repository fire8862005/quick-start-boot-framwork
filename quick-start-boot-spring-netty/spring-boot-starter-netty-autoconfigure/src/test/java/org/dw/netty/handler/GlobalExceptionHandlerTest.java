package org.dw.netty.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;

import org.dw.netty.management.ConnectionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;

/**
 * GlobalExceptionHandler 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description GlobalExceptionHandlerTest
 */
@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {
    
    @Mock
    private ConnectionManager connectionManager;
    
    private GlobalExceptionHandler globalExceptionHandler;
    private EmbeddedChannel channel;
    
    @BeforeEach
    void setUp() {
        globalExceptionHandler = new GlobalExceptionHandler(connectionManager);
        channel = new EmbeddedChannel(globalExceptionHandler);
    }
    
    @Test
    void testDecoderException() {
        // 创建解码异常
        DecoderException decoderException = new DecoderException("解码失败");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(decoderException);
        
        // 验证异常被正确处理
        assertTrue(channel.isActive(), "解码异常不应该关闭连接");
        
        // 验证错误响应被发送
        ByteBuf response = channel.readOutbound();
        assertNotNull(response, "应该发送错误响应");
        
        String responseContent = response.toString(StandardCharsets.UTF_8);
        assertTrue(responseContent.contains("DECODE_ERROR"), "错误响应应包含解码错误代码");
        assertTrue(responseContent.contains("消息解码失败"), "错误响应应包含解码错误消息");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(0, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testEncoderException() {
        // 创建编码异常
        EncoderException encoderException = new EncoderException("编码失败");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(encoderException);
        
        // 验证连接被关闭
        assertFalse(channel.isActive(), "编码异常应该关闭连接");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
        
        // 验证连接管理器被调用
        verify(connectionManager, times(1)).remove(channel);
    }
    
    @Test
    void testIllegalArgumentException() {
        // 创建非法参数异常
        IllegalArgumentException illegalArgException = new IllegalArgumentException("参数错误");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(illegalArgException);
        
        // 验证连接保持活跃
        assertTrue(channel.isActive(), "非法参数异常不应该关闭连接");
        
        // 验证错误响应被发送
        ByteBuf response = channel.readOutbound();
        assertNotNull(response, "应该发送错误响应");
        
        String responseContent = response.toString(StandardCharsets.UTF_8);
        assertTrue(responseContent.contains("INVALID_PARAMETER"), "错误响应应包含参数错误代码");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(0, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testOutOfMemoryError() {
        // 创建内存溢出异常
        OutOfMemoryError outOfMemoryError = new OutOfMemoryError("内存不足");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(outOfMemoryError);
        
        // 验证连接被强制关闭
        assertFalse(channel.isActive(), "内存溢出异常应该强制关闭连接");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testSecurityException() {
        // 创建安全异常
        SecurityException securityException = new SecurityException("安全验证失败");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(securityException);
        
        // 验证连接被关闭
        assertFalse(channel.isActive(), "安全异常应该关闭连接");
        
        // 验证错误响应被发送
        ByteBuf response = channel.readOutbound();
        assertNotNull(response, "应该发送错误响应");
        
        String responseContent = response.toString(StandardCharsets.UTF_8);
        assertTrue(responseContent.contains("SECURITY_ERROR"), "错误响应应包含安全错误代码");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testGenericException() {
        // 创建通用异常
        RuntimeException runtimeException = new RuntimeException("未知错误");
        
        // 触发异常
        channel.pipeline().fireExceptionCaught(runtimeException);
        
        // 验证连接被关闭
        assertFalse(channel.isActive(), "通用异常应该关闭连接");
        
        // 验证错误响应被发送
        ByteBuf response = channel.readOutbound();
        assertNotNull(response, "应该发送错误响应");
        
        String responseContent = response.toString(StandardCharsets.UTF_8);
        assertTrue(responseContent.contains("INTERNAL_ERROR"), "错误响应应包含内部错误代码");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testMultipleExceptions() {
        // 触发多个异常
        channel.pipeline().fireExceptionCaught(new DecoderException("解码失败1"));
        channel.pipeline().fireExceptionCaught(new DecoderException("解码失败2"));
        channel.pipeline().fireExceptionCaught(new EncoderException("编码失败"));
        
        // 验证统计信息
        assertEquals(3, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount()); // 只有编码异常会关闭连接
    }
    
    @Test
    void testExceptionHandlingFailure() {
        // 模拟连接管理器抛出异常
        doThrow(new RuntimeException("连接管理器异常")).when(connectionManager).remove(any());
        
        // 触发编码异常
        channel.pipeline().fireExceptionCaught(new EncoderException("编码失败"));
        
        // 验证连接被强制关闭
        assertFalse(channel.isActive(), "异常处理失败时应该强制关闭连接");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testStatisticsReset() {
        // 触发一些异常
        channel.pipeline().fireExceptionCaught(new DecoderException("解码失败"));
        channel.pipeline().fireExceptionCaught(new EncoderException("编码失败"));
        
        // 验证统计信息
        assertEquals(2, globalExceptionHandler.getExceptionCount());
        assertEquals(1, globalExceptionHandler.getConnectionCloseCount());
        
        // 重置统计信息
        globalExceptionHandler.resetStatistics();
        
        // 验证统计信息被重置
        assertEquals(0, globalExceptionHandler.getExceptionCount());
        assertEquals(0, globalExceptionHandler.getConnectionCloseCount());
    }
    
    @Test
    void testErrorResponseFormat() {
        // 触发解码异常
        channel.pipeline().fireExceptionCaught(new DecoderException("解码失败"));
        
        // 获取错误响应
        ByteBuf response = channel.readOutbound();
        String responseContent = response.toString(StandardCharsets.UTF_8);
        
        // 验证响应格式
        assertTrue(responseContent.contains("\"error\""), "响应应包含error字段");
        assertTrue(responseContent.contains("\"code\""), "响应应包含code字段");
        assertTrue(responseContent.contains("\"message\""), "响应应包含message字段");
        assertTrue(responseContent.contains("\"exceptionId\""), "响应应包含exceptionId字段");
        assertTrue(responseContent.contains("\"timestamp\""), "响应应包含timestamp字段");
        
        // 验证JSON格式正确
        assertTrue(responseContent.startsWith("{"), "响应应该是有效的JSON格式");
        assertTrue(responseContent.endsWith("}"), "响应应该是有效的JSON格式");
    }
    
    @Test
    void testChannelNotWritable() {
        // 关闭通道写入能力
        channel.close();
        
        // 触发解码异常
        channel.pipeline().fireExceptionCaught(new DecoderException("解码失败"));
        
        // 验证没有错误响应被发送（因为通道不可写）
        ByteBuf response = channel.readOutbound();
        assertNull(response, "通道不可写时不应该发送错误响应");
        
        // 验证统计信息
        assertEquals(1, globalExceptionHandler.getExceptionCount());
    }
} 