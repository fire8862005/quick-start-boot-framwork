package org.dw.netty.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.StringToMessageDecoder;
import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.constant.ProtocolNames;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.util.CharsetUtil;

/**
 * Netty编解码器自动配置类
 * <p>
 * 负责配置所有与消息编解码相关的处理器，包括:
 * - JSON与Message对象的互相转换
 * - String与Message对象的互相转换
 * - 基础的String编解码器
 * <p>
 * 此配置类从NettyHandlerAutoConfiguration中分离出来，专注于编解码功能，
 * 使配置结构更清晰。
 *
 * @author praying
 * @date 2024/07/16
 */
@Configuration
public class NettyCodecConfiguration {

    /**
     * 创建StringEncoder
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING_V1)
    public StringEncoder stringEncoder() {
        return new StringEncoder(CharsetUtil.UTF_8);
    }

    /**
     * 创建StringDecoder
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON_V1)
    public StringDecoder stringDecoder() {
        return new StringDecoder(CharsetUtil.UTF_8);
    }
    
    /**
     * 创建JSON到消息解码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON_V1)
    public JsonToMessageDecoder jsonToMessageDecoder(ObjectMapper objectMapper) {
        return new JsonToMessageDecoder(objectMapper);
    }

    /**
     * 创建消息到JSON编码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON_V1)
    public MessageToJsonEncoder messageToJsonEncoder(ObjectMapper objectMapper) {
        return new MessageToJsonEncoder(objectMapper);
    }
    
    /**
     * 创建消息到字符串编码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING_V1)
    public MessageToStringEncoder messageToStringEncoder(ObjectMapper objectMapper) {
        return new MessageToStringEncoder(objectMapper);
    }
    
    /**
     * 创建字符串到消息解码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING_V1)
    public StringToMessageDecoder stringToMessageDecoder() {
        return new StringToMessageDecoder();
    }

} 