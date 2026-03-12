package org.dw.netty.core.config;

import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.dw.netty.core.protocol.strategy.HttpDetectionStrategy;
import org.dw.netty.core.protocol.strategy.JsonDetectionStrategy;
import org.dw.netty.core.protocol.strategy.ProtobufDetectionStrategy;
import org.dw.netty.core.protocol.strategy.RawBinaryDetectionStrategy;
import org.dw.netty.core.protocol.strategy.StringDetectionStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议检测配置类
 * <p>
 * 配置协议检测策略和组合策略。
 * 协议检测策略的优先级顺序：HTTP > JSON > STRING
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "netty.selector", name = "enabled", havingValue = "true")
public class ProtocolDetectionConfiguration {

    /**
     * HTTP协议检测策略
     * <p>
     * 检测传入的数据是否符合HTTP协议格式。
     * 优先级最高，确保HTTP请求能被正确识别。
     *
     * @return HTTP协议检测策略
     */
    @Bean
    @ConditionalOnMissingBean(name = "httpDetectionStrategy")
    public ProtocolDetectionStrategy httpDetectionStrategy() {
        return new HttpDetectionStrategy();
    }

    /**
     * JSON协议检测策略
     * <p>
     * 检测传入的数据是否符合JSON格式。
     * 优先级中等，在HTTP之后检测。
     *
     * @return JSON协议检测策略
     */
    @Bean
    @ConditionalOnMissingBean(name = "jsonDetectionStrategy")
    public ProtocolDetectionStrategy jsonDetectionStrategy() {
        return new JsonDetectionStrategy();
    }

    /**
     * 字符串协议检测策略
     * <p>
     * 检测传入的数据是否符合字符串格式。
     * 优先级最低，作为默认协议检测策略。
     *
     * @return 字符串协议检测策略
     */
    @Bean
    @ConditionalOnMissingBean(name = "stringDetectionStrategy")
    public ProtocolDetectionStrategy stringDetectionStrategy() {
        return new StringDetectionStrategy();
    }

    /**
     * protobuf协议检测策略
     * <p>
     * 检测传入的数据是否符合protobuf协议格式。
     * 优先级最高，确保protobuf请求能被正确识别。
     *
     * @return protobuf协议检测策略
     */
    @Bean
    @ConditionalOnMissingBean(name = "protobufDetectionStrategy")
    public ProtocolDetectionStrategy protobufDetectionStrategy() {
        return new ProtobufDetectionStrategy();
    }

    /**
     * rawBinary协议检测策略
     * <p>
     * 检测传入的数据是否符合rawBinary协议格式。
     * 优先级最高，确保rawBinary请求能被正确识别。
     *
     * @return rawBinary协议检测策略
     */
    @Bean
    @ConditionalOnMissingBean(name = "rawBinaryDetectionStrategy")
    public ProtocolDetectionStrategy rawBinaryDetectionStrategy() {
        return new RawBinaryDetectionStrategy();
    }
} 