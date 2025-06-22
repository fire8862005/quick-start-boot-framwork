package org.dw.netty.codec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/**
 * 编解码器注册中心，管理所有编解码器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description CodecRegistry
 */
@Slf4j
@Component
public class CodecRegistry {

    /**
     * 注入所有编解码器
     */
    @Resource
    private List<MessageCodec> allCodecs;

    /**
     * 解码器映射表
     */
    private final Map<String, MessageDecoder> decoders = new ConcurrentHashMap<>();
    
    /**
     * 编码器映射表
     */
    private final Map<String, MessageEncoder> encoders = new ConcurrentHashMap<>();
    
    /**
     * 编解码器映射表
     */
    private final Map<String, MessageCodec> codecs = new ConcurrentHashMap<>();
    

    
    /**
     * 初始化注册中心
     */
    @PostConstruct
    public void init() {
        registerCodecs();
        log.info("编解码器注册中心初始化完成，共注册 {} 个编解码器", codecs.size());
    }
    
    /**
     * 注册所有编解码器
     */
    private void registerCodecs() {
        if (allCodecs.isEmpty()) {
            log.warn("未发现任何编解码器实现");
            return;
        }
        
        // 按优先级排序
        List<MessageCodec> sortedCodecs = allCodecs.stream()
                .sorted(Comparator.comparingInt(MessageCodec::getPriority))
                .collect(Collectors.toList());
        
        for (MessageCodec codec : sortedCodecs) {
            registerCodec(codec);
        }
    }
    
    /**
     * 注册单个编解码器
     * 
     * @param codec 编解码器
     */
    public void registerCodec(MessageCodec codec) {
        if (codec == null) {
            return;
        }
        
        String codecName = codec.getCodecName();
        MessageCodec.CodecType codecType = codec.getCodecType();
        
        switch (codecType) {
            case DECODER:
                if (codec instanceof MessageDecoder) {
                    decoders.put(codecName, (MessageDecoder) codec);
                    codecs.put(codecName, codec);
                    log.debug("注册解码器: {}", codecName);
                }
                break;
            case ENCODER:
                if (codec instanceof MessageEncoder) {
                    encoders.put(codecName, (MessageEncoder) codec);
                    codecs.put(codecName, codec);
                    log.debug("注册编码器: {}", codecName);
                }
                break;
            case CODEC:
                codecs.put(codecName, codec);
                if (codec instanceof MessageDecoder) {
                    decoders.put(codecName, (MessageDecoder) codec);
                }
                if (codec instanceof MessageEncoder) {
                    encoders.put(codecName, (MessageEncoder) codec);
                }
                log.debug("注册编解码器: {}", codecName);
                break;
        }
    }
    
    /**
     * 获取所有解码器
     * 
     * @return 解码器列表
     */
    public List<MessageDecoder> getDecoders() {
        return new ArrayList<>(decoders.values());
    }
    
    /**
     * 获取所有编码器
     * 
     * @return 编码器列表
     */
    public List<MessageEncoder> getEncoders() {
        return new ArrayList<>(encoders.values());
    }
    
    /**
     * 获取所有编解码器
     * 
     * @return 编解码器列表
     */
    public List<MessageCodec> getAllCodecs() {
        return new ArrayList<>(codecs.values());
    }
    
    /**
     * 根据名称获取解码器
     * 
     * @param name 解码器名称
     * @return 解码器
     */
    public MessageDecoder getDecoder(String name) {
        return decoders.get(name);
    }
    
    /**
     * 根据名称获取编码器
     * 
     * @param name 编码器名称
     * @return 编码器
     */
    public MessageEncoder getEncoder(String name) {
        return encoders.get(name);
    }
    
    /**
     * 根据名称获取编解码器
     * 
     * @param name 编解码器名称
     * @return 编解码器
     */
    public MessageCodec getCodec(String name) {
        return codecs.get(name);
    }
    
    /**
     * 移除编解码器
     * 
     * @param name 编解码器名称
     */
    public void removeCodec(String name) {
        codecs.remove(name);
        decoders.remove(name);
        encoders.remove(name);
        log.debug("移除编解码器: {}", name);
    }
    
    /**
     * 清空所有编解码器
     */
    public void clear() {
        codecs.clear();
        decoders.clear();
        encoders.clear();
        log.debug("清空所有编解码器");
    }
    
    /**
     * 获取编解码器统计信息
     * 
     * @return 统计信息
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalCodecs", codecs.size());
        stats.put("decoders", decoders.size());
        stats.put("encoders", encoders.size());
        stats.put("decoderNames", new ArrayList<>(decoders.keySet()));
        stats.put("encoderNames", new ArrayList<>(encoders.keySet()));
        return stats;
    }
} 