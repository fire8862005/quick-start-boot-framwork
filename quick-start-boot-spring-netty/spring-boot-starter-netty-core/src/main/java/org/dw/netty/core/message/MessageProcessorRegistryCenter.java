package org.dw.netty.core.message;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 消息处理器注册表
 * <p>
 * 负责在 Spring 应用上下文初始化后，自动发现并注册所有实现了
 * {@link MessageProcessor}接口及其子接口的 Bean。
 * <p>
 * 支持的处理器类型：
 * - {@link CommandProcessor} - 只接收处理消息，不自动回复响应
 * - {@link RequestProcessor} - 接收处理消息并自动回复响应
 * - 直接实现{@link MessageProcessor}的自定义处理器
 * <p>
 * 职责分离设计：
 * - MessageHandlerRegistry 专注于处理器的注册管理(扫描、注册、查找)
 * - {@link MessageDispatcherHandler} 专注于消息分发
 * <p>
 * 这种设计符合单一职责原则，提高了代码的模块化和可扩展性。
 *
 * @author praying
 * @date 2024/3/17 21:23
 */
@Slf4j
public class MessageProcessorRegistryCenter implements ApplicationContextAware, InitializingBean {

    private ApplicationContext applicationContext;
    private final Map<Class<? extends Message>, MessageProcessor<?>> handlers = new ConcurrentHashMap<>();

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterPropertiesSet() {
        // 注册所有 CommandHandler
        applicationContext.getBeansOfType(CommandProcessor.class).values().forEach(this::registerHandler);
        // 注册所有 RequestHandler
        applicationContext.getBeansOfType(RequestProcessor.class).values().forEach(this::registerHandler);
        // 注册直接实现 MessageHandler 的处理器（排除已注册的）
        applicationContext.getBeansOfType(MessageProcessor.class).values().stream()
            .filter(handler -> !(handler instanceof CommandProcessor) && !(handler instanceof RequestProcessor))
            .forEach(this::registerHandler);

        log.info("消息处理器扫描注册完成，共注册了 {} 个处理器。", handlers.size());
        logHandlerDetails();
    }

    private void registerHandler(MessageProcessor<?> handler) {
        // Class<?> handlerClass = AopProxyUtils.ultimateTargetClass(handler);
        // ResolvableType resolvableType = ResolvableType.forClass(handlerClass).as(MessageHandler.class);
        // ResolvableType messageType = resolvableType.getGeneric(0);
        // Class<? extends Message> messageClass = (Class<? extends Message>) messageType.resolve();
        Class<? extends Message> messageClass = handler.getMessageType();
        if (messageClass == null) {
            log.warn("无法解析处理器 {} 的消息泛型类型。", handler.getClass().getName());
            return;
        }

        if (handlers.containsKey(messageClass)) {
            log.warn("发现重复的消息处理器，消息类型: {}，已存在的处理器: {}，新的处理器: {}",
                    messageClass.getName(), handlers.get(messageClass).getMessageType().getName(), handler.getClass().getName());
        }

        handlers.put(messageClass, handler);
        
        // 记录处理器类型信息
        String handlerType = getHandlerTypeDescription(handler);
        log.debug("注册{}消息处理器: {} -> {}", 
            handlerType, messageClass.getSimpleName(), handler.getClass().getSimpleName());
    }

    /**
     * 获取处理器类型描述
     */
    private String getHandlerTypeDescription(MessageProcessor<?> handler) {
        if (handler instanceof RequestProcessor) {
            return "请求-响应型";
        } else if (handler instanceof CommandProcessor) {
            return "命令型";
        } else {
            return "自定义";
        }
    }

    /**
     * 记录已注册处理器的详细信息
     */
    private void logHandlerDetails() {
        if (log.isDebugEnabled()) {
            StringBuilder sb = new StringBuilder("\n已注册的消息处理器列表：\n");
            sb.append(String.format("%-30s | %-20s | %s\n", "消息类型", "处理器类型", "处理器类名"));
            sb.append("----------------------------------------------------------------------\n");
            
            handlers.forEach((msgClass, handler) -> {
                String handlerType = getHandlerTypeDescription(handler);
                sb.append(String.format("%-30s | %-20s | %s\n", 
                    msgClass.getSimpleName(), 
                    handlerType,
                    handler.getClass().getSimpleName()));
            });
            
            log.debug(sb.toString());
        }
    }

    /**
     * 根据消息的 Class 类型获取对应的处理器。
     *
     * @param messageClass 消息的 Class
     * @return 对应的 MessageHandler，如果未找到则返回 null
     */
    @SuppressWarnings("unchecked")
    public <T extends Message> MessageProcessor<T> getHandler(Class<T> messageClass) {
        return (MessageProcessor<T>) handlers.get(messageClass);
    }
    
    /**
     * 处理指定的消息
     * <p>
     * 此方法内部执行类型安全的转换和处理器调用。
     * 主要供{@link MessageDispatcherHandler}调用。
     * 
     * @param ctx 通道处理上下文
     * @param message 待处理的消息
     * @return 是否找到并成功处理了消息
     */
    @SuppressWarnings("unchecked")
    public boolean handleMessage(ChannelHandlerContext ctx, Message message) {
        MessageProcessor<Message> handler = (MessageProcessor<Message>) handlers.get(message.getMessageType());
        if (handler != null) {
            try {
                handler.handle(ctx, message);
                return true;
            } catch (Exception e) {
                log.error("消息处理异常: [消息类型={}], 异常: {}", 
                        message.getMessageType().getSimpleName(), e.getMessage(), e);
                ctx.fireExceptionCaught(e);
                return true; // 尽管出现异常，但处理器仍然存在
            }
        }
        return false;
    }
} 