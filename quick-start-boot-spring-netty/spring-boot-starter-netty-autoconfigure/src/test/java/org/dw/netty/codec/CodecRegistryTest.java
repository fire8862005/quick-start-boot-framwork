package org.dw.netty.codec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 编解码器注册中心测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description CodecRegistryTest
 */
@ExtendWith(MockitoExtension.class)
class CodecRegistryTest {
    
    private CodecRegistry codecRegistry;
    
    @Mock
    private MessageDecoder mockDecoder;
    
    @Mock
    private MessageEncoder mockEncoder;
    
    @Mock
    private MessageCodec mockCodec;
    
    @BeforeEach
    void setUp() {
        codecRegistry = new CodecRegistry();
    }
    
    @Test
    void testRegisterDecoder() {
        // Given
        when(mockDecoder.getCodecName()).thenReturn("TestDecoder");
        when(mockDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        
        // When
        codecRegistry.registerCodec(mockDecoder);
        
        // Then
        List<MessageDecoder> decoders = codecRegistry.getDecoders();
        assertEquals(1, decoders.size());
        assertEquals(mockDecoder, decoders.get(0));
        
        MessageDecoder foundDecoder = codecRegistry.getDecoder("TestDecoder");
        assertEquals(mockDecoder, foundDecoder);
    }
    
    @Test
    void testRegisterEncoder() {
        // Given
        when(mockEncoder.getCodecName()).thenReturn("TestEncoder");
        when(mockEncoder.getCodecType()).thenReturn(MessageCodec.CodecType.ENCODER);
        
        // When
        codecRegistry.registerCodec(mockEncoder);
        
        // Then
        List<MessageEncoder> encoders = codecRegistry.getEncoders();
        assertEquals(1, encoders.size());
        assertEquals(mockEncoder, encoders.get(0));
        
        MessageEncoder foundEncoder = codecRegistry.getEncoder("TestEncoder");
        assertEquals(mockEncoder, foundEncoder);
    }
    
    @Test
    void testRegisterCodec() {
        // Given
        when(mockCodec.getCodecName()).thenReturn("TestCodec");
        when(mockCodec.getCodecType()).thenReturn(MessageCodec.CodecType.CODEC);
        
        // When
        codecRegistry.registerCodec(mockCodec);
        
        // Then
        List<MessageCodec> codecs = codecRegistry.getAllCodecs();
        assertEquals(1, codecs.size());
        assertEquals(mockCodec, codecs.get(0));
        
        MessageCodec foundCodec = codecRegistry.getCodec("TestCodec");
        assertEquals(mockCodec, foundCodec);
    }
    
    @Test
    void testRemoveCodec() {
        // Given
        when(mockDecoder.getCodecName()).thenReturn("TestDecoder");
        when(mockDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        codecRegistry.registerCodec(mockDecoder);
        
        // When
        codecRegistry.removeCodec("TestDecoder");
        
        // Then
        List<MessageDecoder> decoders = codecRegistry.getDecoders();
        assertTrue(decoders.isEmpty());
        
        MessageDecoder foundDecoder = codecRegistry.getDecoder("TestDecoder");
        assertNull(foundDecoder);
    }
    
    @Test
    void testClear() {
        // Given
        when(mockDecoder.getCodecName()).thenReturn("TestDecoder");
        when(mockDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        when(mockEncoder.getCodecName()).thenReturn("TestEncoder");
        when(mockEncoder.getCodecType()).thenReturn(MessageCodec.CodecType.ENCODER);
        
        codecRegistry.registerCodec(mockDecoder);
        codecRegistry.registerCodec(mockEncoder);
        
        // When
        codecRegistry.clear();
        
        // Then
        List<MessageDecoder> decoders = codecRegistry.getDecoders();
        List<MessageEncoder> encoders = codecRegistry.getEncoders();
        List<MessageCodec> codecs = codecRegistry.getAllCodecs();
        
        assertTrue(decoders.isEmpty());
        assertTrue(encoders.isEmpty());
        assertTrue(codecs.isEmpty());
    }
    
    @Test
    void testGetStatistics() {
        // Given
        when(mockDecoder.getCodecName()).thenReturn("TestDecoder");
        when(mockDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        when(mockEncoder.getCodecName()).thenReturn("TestEncoder");
        when(mockEncoder.getCodecType()).thenReturn(MessageCodec.CodecType.ENCODER);
        
        codecRegistry.registerCodec(mockDecoder);
        codecRegistry.registerCodec(mockEncoder);
        
        // When
        Map<String, Object> stats = codecRegistry.getStatistics();
        
        // Then
        assertEquals(2, stats.get("totalCodecs"));
        assertEquals(1, stats.get("decoders"));
        assertEquals(1, stats.get("encoders"));
        
        @SuppressWarnings("unchecked")
        List<String> decoderNames = (List<String>) stats.get("decoderNames");
        @SuppressWarnings("unchecked")
        List<String> encoderNames = (List<String>) stats.get("encoderNames");
        
        assertEquals(1, decoderNames.size());
        assertEquals("TestDecoder", decoderNames.get(0));
        assertEquals(1, encoderNames.size());
        assertEquals("TestEncoder", encoderNames.get(0));
    }
    
    @Test
    void testPrioritySorting() {
        // Given
        MessageDecoder highPriorityDecoder = mock(MessageDecoder.class);
        MessageDecoder lowPriorityDecoder = mock(MessageDecoder.class);
        
        when(highPriorityDecoder.getCodecName()).thenReturn("HighPriorityDecoder");
        when(highPriorityDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        when(highPriorityDecoder.getPriority()).thenReturn(1);
        
        when(lowPriorityDecoder.getCodecName()).thenReturn("LowPriorityDecoder");
        when(lowPriorityDecoder.getCodecType()).thenReturn(MessageCodec.CodecType.DECODER);
        when(lowPriorityDecoder.getPriority()).thenReturn(100);
        
        // When
        codecRegistry.registerCodec(lowPriorityDecoder);
        codecRegistry.registerCodec(highPriorityDecoder);
        
        // Then
        List<MessageDecoder> decoders = codecRegistry.getDecoders();
        assertEquals(2, decoders.size());
        // 高优先级的应该在前面
        assertEquals(highPriorityDecoder, decoders.get(0));
        assertEquals(lowPriorityDecoder, decoders.get(1));
    }
} 