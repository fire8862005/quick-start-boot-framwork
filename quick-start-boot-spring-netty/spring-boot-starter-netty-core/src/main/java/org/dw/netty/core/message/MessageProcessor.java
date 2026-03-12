package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;

import io.netty.channel.ChannelHandlerContext;

/**
 * 消息处理器接口
 * <p>
 * 所有需要处理特定类型消息的组件都应该实现此接口或其子接口。
 * 每个实现类通过泛型参数指定它能处理的消息类型，确保类型安全。
 * <p>
 * 框架提供了两种主要的消息处理模式：
 * - {@link CommandProcessor} - 只接收处理消息，不自动回复响应
 * - {@link RequestProcessor} - 接收处理消息并自动回复响应
 * <p>
 * 实现提示：
 * - 大多数情况下，应该选择使用 AbstractCommandProcessor 或 AbstractRequestProcessor
 * - 仅在需要完全自定义处理行为时再直接实现 MessageProcessor
 * - 推荐使用 {@link AbstractCommandProcessor}、{@link AbstractRequestProcessor} 作为基类
 * <p>
 * 框架处理流程：
 * - {@link MessageProcessorRegistrar} 负责扫描并注册消息处理器
 * - {@link MessageProcessorRegistry} 负责维护消息类型到处理器的映射
 * - {@link MessageDispatcherHandler} 负责在接收到消息时调用统一分发服务
 * <p>
 * 此设计遵循单一职责原则，将处理器管理和消息分发职责分离。
 *
 * @param <T> 此处理器能处理的消息类型
 * @author praying
 * @date 2024/3/17 21:23
 */
public interface MessageProcessor<T extends Message> {

    /**
     * 处理指定的消息
     * <p>
     * 这是所有消息处理器必须实现的核心方法。
     * 
     * @param ctx 通道上下文，提供对通道和管道的访问
     * @param message 需要处理的消息
     */
    void handle(ChannelHandlerContext ctx, T message);

    /**
     * 获取此处理器能处理的消息类型
     * <p>
     * 此方法用于消息路由和处理器注册。框架通过此方法确定哪个处理器
     * 应该处理特定类型的消息。
     * 
     * @return 此处理器能处理的消息类的Class对象
     */
    Class<T> getMessageType();
}