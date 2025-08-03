package org.dw.mqtt.config;

import org.dw.mqtt.router.HandlerMarkConstants;
import org.dw.mqtt.router.RoutingStrategyType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * MQTT消息路由器配置属性
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "spring.mqtt.router")
public class MQTTMessageRouterProperties {

    /**
     * 是否启用消息路由功能
     */
    private boolean enabled = true;

    /**
     * 路由策略类型
     * 可选值：topic-based, regex-based, content-based, composite
     */
    private RoutingStrategyType strategy = RoutingStrategyType.TOPIC_BASED;

    /**
     * 默认处理器标记
     */
    private String defaultHandlerMark = HandlerMarkConstants.DEFAULT;

    /**
     * 错误处理器标记
     */
    private String errorHandlerMark = HandlerMarkConstants.ERROR_HANDLER;

    /**
     * 是否启用路由日志
     */
    private boolean enableRoutingLog = true;

    /**
     * 路由策略配置
     */
    private StrategyConfig strategyConfig = new StrategyConfig();

    @Getter
    @Setter
    public static class StrategyConfig {
        
        /**
         * 主题前缀映射配置
         * 格式：prefix=handlerMark
         */
        private String[] topicPrefixMappings = {
            "device/=" + HandlerMarkConstants.DEVICE_MANAGEMENT,
            "sensor/=" + HandlerMarkConstants.SENSOR_DATA, 
            "control/=" + HandlerMarkConstants.CONTROL_COMMAND,
            "system/=" + HandlerMarkConstants.SYSTEM_MESSAGE
        };

        /**
         * 正则表达式映射配置
         * 格式：pattern=handlerMark
         */
        private String[] regexMappings = {
            "device/.*/(register|heartbeat)=" + HandlerMarkConstants.DEVICE_MANAGEMENT,
            "sensor/.*/(data|alarm)=" + HandlerMarkConstants.SENSOR_DATA,
            "control/.*/(command|response)=" + HandlerMarkConstants.CONTROL_COMMAND
        };

        /**
         * 内容关键词映射配置
         * 格式：keyword=handlerMark
         */
        private String[] contentMappings = {
            "\"type\":\"device\"=" + HandlerMarkConstants.DEVICE_MANAGEMENT,
            "\"type\":\"sensor\"=" + HandlerMarkConstants.SENSOR_DATA,
            "\"type\":\"control\"=" + HandlerMarkConstants.CONTROL_COMMAND
        };
    }
    
    /**
     * 设置策略类型（支持字符串和枚举）
     */
    public void setStrategy(String strategy) {
        this.strategy = RoutingStrategyType.fromValue(strategy);
    }
    
    /**
     * 设置策略类型（枚举方式）
     */
    public void setStrategy(RoutingStrategyType strategy) {
        this.strategy = strategy;
    }
    
    /**
     * 验证配置的有效性
     */
    public boolean isValid() {
        // 验证处理器标记
        if (!HandlerMarkConstants.isValidHandlerMark(defaultHandlerMark)) {
            return false;
        }
        if (!HandlerMarkConstants.isValidHandlerMark(errorHandlerMark)) {
            return false;
        }
        
        // 验证策略类型
        return strategy != null;
    }
} 