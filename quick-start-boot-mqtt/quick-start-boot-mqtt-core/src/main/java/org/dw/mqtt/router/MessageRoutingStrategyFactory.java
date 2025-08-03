package org.dw.mqtt.router;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.dw.mqtt.config.MQTTMessageRouterProperties;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 消息路由策略工厂
 * 根据配置创建相应的路由策略
 */
@Slf4j
@Component
public class MessageRoutingStrategyFactory {

    /**
     * 根据配置创建路由策略
     */
    public MessageRoutingStrategy createStrategy(MQTTMessageRouterProperties properties) {
        RoutingStrategyType strategyType = properties.getStrategy();
        
        return switch (strategyType) {
            case TOPIC_BASED -> createTopicBasedStrategy(properties);
            case REGEX_BASED -> createRegexBasedStrategy(properties);
            case CONTENT_BASED -> createContentBasedStrategy(properties);
            case COMPOSITE -> createCompositeStrategy(properties);
            default -> {
                log.warn("Unknown routing strategy: {}, using topic-based strategy", strategyType);
                yield createTopicBasedStrategy(properties);
            }
        };
    }

    /**
     * 创建基于主题前缀的路由策略
     */
    private MessageRoutingStrategy createTopicBasedStrategy(MQTTMessageRouterProperties properties) {
        Map<String, String> prefixMappings = parseMappings(properties.getStrategyConfig().getTopicPrefixMappings());
        
        return message -> {
            String topic = message.getTopic();
            for (Map.Entry<String, String> entry : prefixMappings.entrySet()) {
                if (topic.startsWith(entry.getKey())) {
                    return entry.getValue();
                }
            }
            return properties.getDefaultHandlerMark();
        };
    }

    /**
     * 创建基于正则表达式的路由策略
     */
    private MessageRoutingStrategy createRegexBasedStrategy(MQTTMessageRouterProperties properties) {
        Map<Pattern, String> patternMappings = new HashMap<>();
        
        for (String mapping : properties.getStrategyConfig().getRegexMappings()) {
            String[] parts = mapping.split("=", 2);
            if (parts.length == 2) {
                patternMappings.put(Pattern.compile(parts[0]), parts[1]);
            }
        }
        
        return message -> {
            String topic = message.getTopic();
            for (Map.Entry<Pattern, String> entry : patternMappings.entrySet()) {
                if (entry.getKey().matcher(topic).matches()) {
                    return entry.getValue();
                }
            }
            return properties.getDefaultHandlerMark();
        };
    }

    /**
     * 创建基于消息内容的路由策略
     */
    private MessageRoutingStrategy createContentBasedStrategy(MQTTMessageRouterProperties properties) {
        Map<String, String> contentMappings = parseMappings(properties.getStrategyConfig().getContentMappings());
        
        return message -> {
            try {
                String content = new String(message.getPayload());
                for (Map.Entry<String, String> entry : contentMappings.entrySet()) {
                    if (content.contains(entry.getKey())) {
                        return entry.getValue();
                    }
                }
            } catch (Exception e) {
                log.debug("Error parsing message content for routing", e);
            }
            return properties.getDefaultHandlerMark();
        };
    }

    /**
     * 创建组合路由策略
     */
    private MessageRoutingStrategy createCompositeStrategy(MQTTMessageRouterProperties properties) {
        MessageRoutingStrategy topicStrategy = createTopicBasedStrategy(properties);
        MessageRoutingStrategy regexStrategy = createRegexBasedStrategy(properties);
        MessageRoutingStrategy contentStrategy = createContentBasedStrategy(properties);
        
        return MessageRoutingStrategy.compositeRouting(topicStrategy, regexStrategy, contentStrategy);
    }

    /**
     * 解析映射配置
     */
    private Map<String, String> parseMappings(String[] mappings) {
        Map<String, String> result = new HashMap<>();
        for (String mapping : mappings) {
            String[] parts = mapping.split("=", 2);
            if (parts.length == 2) {
                result.put(parts[0], parts[1]);
            }
        }
        return result;
    }
} 