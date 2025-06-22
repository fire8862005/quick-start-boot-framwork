package org.dw.netty.handler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.message.Message;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 消息处理器注册中心，负责管理所有消息处理器
 * 
 * @author praying
 * @date 2024/3/18 22:40
 * @description MessageHandlerRegistry
 */
@Slf4j
@Component
public class MessageHandlerRegistry implements BeanPostProcessor {

    private final Map<Class<? extends Message>, MessageHandler<? extends Message>> handlerMap = new ConcurrentHashMap<>();

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof MessageHandler) {
            registerHandler((MessageHandler<? extends Message>) bean);
        }
        return bean;
    }

    /**
     * 注册消息处理器
     * 
     * @param handler 消息处理器
     */
    private void registerHandler(MessageHandler<? extends Message> handler) {
        Class<? extends Message> messageType = handler.getMessageType();
        
        if (handlerMap.containsKey(messageType)) {
            log.warn("重复的消息处理器注册，消息类型: {}, 新处理器: {}, 已存在处理器: {}", 
                    messageType.getSimpleName(), 
                    handler.getHandlerName(), 
                    handlerMap.get(messageType).getHandlerName());
            return;
        }
        
        handlerMap.put(messageType, handler);
        log.info("注册消息处理器: {} -> {}", messageType.getSimpleName(), handler.getHandlerName());
    }

    /**
     * 获取消息处理器
     * 
     * @param messageType 消息类型
     * @return 消息处理器
     */
    @SuppressWarnings("unchecked")
    public <T extends Message> MessageHandler<T> getHandler(Class<T> messageType) {
        return (MessageHandler<T>) handlerMap.get(messageType);
    }

    /**
     * 处理消息（类型安全的方法）
     * 
     * @param message 消息对象
     */
    @SuppressWarnings("unchecked")
    public void handleMessage(Message message) {
        if (message == null) {
            log.warn("消息为空，忽略处理");
            return;
        }

        Class<? extends Message> messageType = message.getClass();
        MessageHandler<? extends Message> handler = handlerMap.get(messageType);

        if (handler == null) {
            log.warn("未找到消息处理器，消息类型: {}, 消息ID: {}", 
                    message.getMessageType(), message.getMessageId());
            return;
        }

        try {
            log.debug("处理消息: {} - {}", message.getMessageType(), message.getMessageId());
            // 由于注册时已经确保了类型匹配，这里可以安全地进行类型转换
            ((MessageHandler<Message>) handler).handle(message);
        } catch (Exception e) {
            log.error("消息处理异常: {} - {}", message.getMessageType(), message.getMessageId(), e);
            throw e; // 重新抛出异常，让上层处理
        }
    }

    /**
     * 检查是否存在指定类型的处理器
     * 
     * @param messageType 消息类型
     * @return 是否存在处理器
     */
    public boolean hasHandler(Class<? extends Message> messageType) {
        return handlerMap.containsKey(messageType);
    }

    /**
     * 获取所有已注册的处理器数量
     * 
     * @return 处理器数量
     */
    public int getHandlerCount() {
        return handlerMap.size();
    }

    /**
     * 获取所有已注册的消息类型
     * 
     * @return 消息类型集合
     */
    public java.util.Set<Class<? extends Message>> getRegisteredMessageTypes() {
        return handlerMap.keySet();
    }
} 