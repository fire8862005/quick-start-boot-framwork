package org.dw.mqtt.config;

import org.dw.mqtt.router.HandlerMarkConstants;
import org.dw.mqtt.router.RoutingStrategyType;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import lombok.extern.slf4j.Slf4j;

/**
 * MQTT消息路由器配置验证器
 * 验证配置的有效性并提供错误信息
 */
@Slf4j
@Component
public class MQTTMessageRouterConfigValidator implements Validator {

    @Override
    public boolean supports(Class<?> clazz) {
        return MQTTMessageRouterProperties.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(Object target, Errors errors) {
        MQTTMessageRouterProperties properties = (MQTTMessageRouterProperties) target;
        
        // 验证路由策略类型
        validateRoutingStrategy(properties, errors);
        
        // 验证处理器标记
        validateHandlerMarks(properties, errors);
        
        // 验证策略配置
        validateStrategyConfig(properties, errors);
    }
    
    /**
     * 验证路由策略类型
     */
    private void validateRoutingStrategy(MQTTMessageRouterProperties properties, Errors errors) {
        RoutingStrategyType strategy = properties.getStrategy();
        if (strategy == null) {
            errors.rejectValue("strategy", "invalid.strategy", "路由策略不能为空");
            return;
        }
        
        if (!RoutingStrategyType.isValid(strategy.getValue())) {
            errors.rejectValue("strategy", "invalid.strategy", 
                "无效的路由策略类型: " + strategy.getValue() + 
                "，有效值: " + String.join(", ", 
                    RoutingStrategyType.TOPIC_BASED.getValue(),
                    RoutingStrategyType.REGEX_BASED.getValue(),
                    RoutingStrategyType.CONTENT_BASED.getValue(),
                    RoutingStrategyType.COMPOSITE.getValue()));
        }
    }
    
    /**
     * 验证处理器标记
     */
    private void validateHandlerMarks(MQTTMessageRouterProperties properties, Errors errors) {
        String defaultHandlerMark = properties.getDefaultHandlerMark();
        String errorHandlerMark = properties.getErrorHandlerMark();
        
        if (!HandlerMarkConstants.isValidHandlerMark(defaultHandlerMark)) {
            errors.rejectValue("defaultHandlerMark", "invalid.handler.mark", 
                "无效的默认处理器标记: " + defaultHandlerMark + 
                "，有效值: " + String.join(", ", HandlerMarkConstants.getAllHandlerMarks()));
        }
        
        if (!HandlerMarkConstants.isValidHandlerMark(errorHandlerMark)) {
            errors.rejectValue("errorHandlerMark", "invalid.handler.mark", 
                "无效的错误处理器标记: " + errorHandlerMark + 
                "，有效值: " + String.join(", ", HandlerMarkConstants.getAllHandlerMarks()));
        }
    }
    
    /**
     * 验证策略配置
     */
    private void validateStrategyConfig(MQTTMessageRouterProperties properties, Errors errors) {
        MQTTMessageRouterProperties.StrategyConfig config = properties.getStrategyConfig();
        
        // 验证主题前缀映射
        validateMappings(config.getTopicPrefixMappings(), "topicPrefixMappings", errors);
        
        // 验证正则表达式映射
        validateMappings(config.getRegexMappings(), "regexMappings", errors);
        
        // 验证内容映射
        validateMappings(config.getContentMappings(), "contentMappings", errors);
    }
    
    /**
     * 验证映射配置
     */
    private void validateMappings(String[] mappings, String fieldName, Errors errors) {
        if (mappings == null) {
            return;
        }
        
        for (int i = 0; i < mappings.length; i++) {
            String mapping = mappings[i];
            if (mapping == null || mapping.trim().isEmpty()) {
                errors.rejectValue("strategyConfig." + fieldName + "[" + i + "]", 
                    "invalid.mapping", "映射配置不能为空");
                continue;
            }
            
            String[] parts = mapping.split("=", 2);
            if (parts.length != 2) {
                errors.rejectValue("strategyConfig." + fieldName + "[" + i + "]", 
                    "invalid.mapping.format", "映射配置格式错误，应为: pattern=handlerMark");
                continue;
            }
            
            String handlerMark = parts[1];
            if (!HandlerMarkConstants.isValidHandlerMark(handlerMark)) {
                errors.rejectValue("strategyConfig." + fieldName + "[" + i + "]", 
                    "invalid.handler.mark", "无效的处理器标记: " + handlerMark);
            }
        }
    }
} 