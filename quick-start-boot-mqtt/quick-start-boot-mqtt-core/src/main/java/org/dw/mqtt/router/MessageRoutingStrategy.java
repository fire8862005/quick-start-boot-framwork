package org.dw.mqtt.router;

import org.dw.mqtt.message.MQTTMessage;

/**
 * MQTT消息路由策略接口
 * 允许用户自定义消息路由逻辑
 */
@FunctionalInterface
public interface MessageRoutingStrategy {
    
    /**
     * 确定消息应该路由到哪个处理器标记
     * 
     * @param message MQTT消息
     * @return 处理器标记，如果返回null则使用默认处理器
     */
    String routeMessage(MQTTMessage message);
    
    /**
     * 默认路由策略：基于主题前缀路由
     */
    static MessageRoutingStrategy topicBasedRouting() {
        return message -> {
            String topic = message.getTopic();
            if (topic.startsWith("device/")) {
                return HandlerMarkConstants.DEVICE_MANAGEMENT;
            } else if (topic.startsWith("sensor/")) {
                return HandlerMarkConstants.SENSOR_DATA;
            } else if (topic.startsWith("control/")) {
                return HandlerMarkConstants.CONTROL_COMMAND;
            } else if (topic.startsWith("system/")) {
                return HandlerMarkConstants.SYSTEM_MESSAGE;
            }
            return HandlerMarkConstants.DEFAULT;
        };
    }
    
    /**
     * 基于正则表达式的路由策略
     */
    static MessageRoutingStrategy regexBasedRouting() {
        return message -> {
            String topic = message.getTopic();
            if (topic.matches("device/.*/(register|heartbeat)")) {
                return HandlerMarkConstants.DEVICE_MANAGEMENT;
            } else if (topic.matches("sensor/.*/(data|alarm)")) {
                return HandlerMarkConstants.SENSOR_DATA;
            } else if (topic.matches("control/.*/(command|response)")) {
                return HandlerMarkConstants.CONTROL_COMMAND;
            }
            return HandlerMarkConstants.DEFAULT;
        };
    }
    
    /**
     * 基于消息内容的路由策略
     */
    static MessageRoutingStrategy contentBasedRouting() {
        return message -> {
            try {
                String content = new String(message.getPayload());
                if (content.contains("\"type\":\"device\"")) {
                    return HandlerMarkConstants.DEVICE_MANAGEMENT;
                } else if (content.contains("\"type\":\"sensor\"")) {
                    return HandlerMarkConstants.SENSOR_DATA;
                } else if (content.contains("\"type\":\"control\"")) {
                    return HandlerMarkConstants.CONTROL_COMMAND;
                }
            } catch (Exception e) {
                // 忽略解析错误，使用默认路由
            }
            return HandlerMarkConstants.DEFAULT;
        };
    }
    
    /**
     * 组合多个路由策略
     */
    static MessageRoutingStrategy compositeRouting(MessageRoutingStrategy... strategies) {
        return message -> {
            for (MessageRoutingStrategy strategy : strategies) {
                String result = strategy.routeMessage(message);
                if (result != null && !HandlerMarkConstants.DEFAULT.equals(result)) {
                    return result;
                }
            }
            return HandlerMarkConstants.DEFAULT;
        };
    }
} 