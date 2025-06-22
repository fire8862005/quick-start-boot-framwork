package org.dw.netty.service.impl;

import java.util.List;
import java.util.Map;

import org.dw.netty.codec.CodecRegistry;
import org.dw.netty.codec.MessageCodec;
import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.service.NettyCodecService;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Netty编解码器服务实现
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettyCodecServiceImpl
 */
@Service
@RequiredArgsConstructor
public class NettyCodecServiceImpl implements NettyCodecService {
    
    private final CodecRegistry codecRegistry;
    
    @Override
    public void registerCodec(MessageCodec codec) {
        codecRegistry.registerCodec(codec);
    }
    
    @Override
    public void registerDecoder(MessageDecoder decoder) {
        codecRegistry.registerCodec(decoder);
    }
    
    @Override
    public void registerEncoder(MessageEncoder encoder) {
        codecRegistry.registerCodec(encoder);
    }
    
    @Override
    public List<MessageDecoder> getDecoders() {
        return codecRegistry.getDecoders();
    }
    
    @Override
    public List<MessageEncoder> getEncoders() {
        return codecRegistry.getEncoders();
    }
    
    @Override
    public List<MessageCodec> getAllCodecs() {
        return codecRegistry.getAllCodecs();
    }
    
    @Override
    public MessageDecoder getDecoder(String name) {
        return codecRegistry.getDecoder(name);
    }
    
    @Override
    public MessageEncoder getEncoder(String name) {
        return codecRegistry.getEncoder(name);
    }
    
    @Override
    public MessageCodec getCodec(String name) {
        return codecRegistry.getCodec(name);
    }
    
    @Override
    public void removeCodec(String name) {
        codecRegistry.removeCodec(name);
    }
    
    @Override
    public void clear() {
        codecRegistry.clear();
    }
    
    @Override
    public Map<String, Object> getStatistics() {
        return codecRegistry.getStatistics();
    }
} 