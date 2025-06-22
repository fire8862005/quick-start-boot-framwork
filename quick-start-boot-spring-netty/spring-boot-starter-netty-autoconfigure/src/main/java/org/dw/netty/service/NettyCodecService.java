package org.dw.netty.service;

import java.util.List;
import java.util.Map;

import org.dw.netty.codec.MessageCodec;
import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;

/**
 * Netty编解码器服务接口，提供用户友好的API
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettyCodecService
 */
public interface NettyCodecService {
    
    /**
     * 注册编解码器
     * 
     * @param codec 编解码器
     */
    void registerCodec(MessageCodec codec);
    
    /**
     * 注册解码器
     * 
     * @param decoder 解码器
     */
    void registerDecoder(MessageDecoder decoder);
    
    /**
     * 注册编码器
     * 
     * @param encoder 编码器
     */
    void registerEncoder(MessageEncoder encoder);
    
    /**
     * 获取所有解码器
     * 
     * @return 解码器列表
     */
    List<MessageDecoder> getDecoders();
    
    /**
     * 获取所有编码器
     * 
     * @return 编码器列表
     */
    List<MessageEncoder> getEncoders();
    
    /**
     * 获取所有编解码器
     * 
     * @return 编解码器列表
     */
    List<MessageCodec> getAllCodecs();
    
    /**
     * 根据名称获取解码器
     * 
     * @param name 解码器名称
     * @return 解码器
     */
    MessageDecoder getDecoder(String name);
    
    /**
     * 根据名称获取编码器
     * 
     * @param name 编码器名称
     * @return 编码器
     */
    MessageEncoder getEncoder(String name);
    
    /**
     * 根据名称获取编解码器
     * 
     * @param name 编解码器名称
     * @return 编解码器
     */
    MessageCodec getCodec(String name);
    
    /**
     * 移除编解码器
     * 
     * @param name 编解码器名称
     */
    void removeCodec(String name);
    
    /**
     * 清空所有编解码器
     */
    void clear();
    
    /**
     * 获取编解码器统计信息
     * 
     * @return 统计信息
     */
    Map<String, Object> getStatistics();
} 