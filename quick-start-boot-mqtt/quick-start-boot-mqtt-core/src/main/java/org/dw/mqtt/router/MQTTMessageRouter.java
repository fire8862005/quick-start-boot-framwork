package org.dw.mqtt.router;

import org.dw.mqtt.message.MQTTMessage;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandlerContainer;

/**
 * MQTT消息路由器
 * 提供灵活的消息路由能力，支持用户自定义路由策略
 */
@Slf4j
@Component
public class MQTTMessageRouter {

    private final ChainHandlerContainer<MQTTMessage> chainHandlerContainer;
    private MessageRoutingStrategy routingStrategy;
    private String defaultHandlerMark = HandlerMarkConstants.DEFAULT;
    private String errorHandlerMark = HandlerMarkConstants.ERROR_HANDLER;

    public MQTTMessageRouter(ChainHandlerContainer<MQTTMessage> chainHandlerContainer) {
        this.chainHandlerContainer = chainHandlerContainer;
        // 默认使用基于主题的路由策略
        this.routingStrategy = MessageRoutingStrategy.topicBasedRouting();
    }

    /**
     * 设置路由策略
     */
    public void setRoutingStrategy(MessageRoutingStrategy routingStrategy) {
        this.routingStrategy = routingStrategy;
        log.info("Routing strategy updated: {}", routingStrategy.getClass().getSimpleName());
    }

    /**
     * 设置默认处理器标记
     */
    public void setDefaultHandlerMark(String defaultHandlerMark) {
        if (HandlerMarkConstants.isValidHandlerMark(defaultHandlerMark)) {
            this.defaultHandlerMark = defaultHandlerMark;
            log.info("Default handler mark set to: {}", defaultHandlerMark);
        } else {
            log.warn("Invalid handler mark: {}, using default", defaultHandlerMark);
            this.defaultHandlerMark = HandlerMarkConstants.DEFAULT;
        }
    }

    /**
     * 设置错误处理器标记
     */
    public void setErrorHandlerMark(String errorHandlerMark) {
        if (HandlerMarkConstants.isValidHandlerMark(errorHandlerMark)) {
            this.errorHandlerMark = errorHandlerMark;
            log.info("Error handler mark set to: {}", errorHandlerMark);
        } else {
            log.warn("Invalid error handler mark: {}, using default", errorHandlerMark);
            this.errorHandlerMark = HandlerMarkConstants.ERROR_HANDLER;
        }
    }

    /**
     * 路由消息
     */
    public void routeMessage(MQTTMessage message) {
        try {
            String handlerMark = routingStrategy.routeMessage(message);
            
            if (handlerMark == null) {
                handlerMark = defaultHandlerMark;
            }
            
            log.debug("Routing message from topic '{}' to handler '{}'", 
                     message.getTopic(), handlerMark);
            
            chainHandlerContainer.perform(handlerMark, message);
            
        } catch (Exception e) {
            log.error("Error routing message from topic: {}", message.getTopic(), e);
            // 错误处理：使用错误处理器
            try {
                chainHandlerContainer.perform(errorHandlerMark, message);
            } catch (Exception ex) {
                log.error("Error in error handler for topic: {}", message.getTopic(), ex);
            }
        }
    }

    /**
     * 获取当前路由策略
     */
    public MessageRoutingStrategy getRoutingStrategy() {
        return routingStrategy;
    }

    /**
     * 获取默认处理器标记
     */
    public String getDefaultHandlerMark() {
        return defaultHandlerMark;
    }

    /**
     * 获取错误处理器标记
     */
    public String getErrorHandlerMark() {
        return errorHandlerMark;
    }
} 