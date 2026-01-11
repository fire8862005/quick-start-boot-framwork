package org.dw.netty.core.handle.out;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.springframework.beans.factory.annotation.Autowired;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * 出站消息拦截处理器
 * <p>
 * 允许在消息发送前进行拦截和修改。
 * 可用于实现消息过滤、增强、验证等功能。
 *
 * @author praying
 * @date 2024/07/02
 */
@Slf4j
@ChannelHandler.Sharable
public class OutboundMessageInterceptorHandler extends ChannelOutboundHandlerAdapter {

    /**
     * 按消息类型存储的拦截器映射
     */
    private final Map<Class<?>, List<OutboundMessageInterceptor<?>>> interceptors = new HashMap<>();

    /**
     * 构造函数，自动注入所有OutboundMessageInterceptor实现
     * 
     * @param interceptorList 所有OutboundMessageInterceptor实现的列表，可能为空
     */
    @Autowired(required = false)
    public OutboundMessageInterceptorHandler(List<OutboundMessageInterceptor<?>> interceptorList) {
        if (interceptorList != null && !interceptorList.isEmpty()) {
            log.info("发现{}个出站消息拦截器", interceptorList.size());
            
            // 注册所有拦截器
            for (OutboundMessageInterceptor<?> interceptor : interceptorList) {
                registerInterceptor(interceptor);
            }
        } else {
            log.info("未发现出站消息拦截器");
        }
    }

    /**
     * 注册拦截器
     * 
     * @param <T> 消息类型
     * @param interceptor 要注册的拦截器
     */
    private <T extends Message> void registerInterceptor(OutboundMessageInterceptor<T> interceptor) {
        Class<T> type = interceptor.getMessageType();
        interceptors.computeIfAbsent(type, k -> new ArrayList<>()).add(interceptor);
        log.debug("注册出站消息拦截器: {} -> {} (优先级: {})",
                type.getSimpleName(),
                interceptor.getClass().getSimpleName(),
                interceptor.getOrder());
    }

    /**
     * 处理出站消息
     * <p>
     * 在消息发送前进行拦截处理
     *
     * @param ctx 通道处理上下文
     * @param msg 出站消息对象
     * @param promise 通道写入操作的Promise
     */
    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        // 获取连接ID
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        try {
            // 如果不是Message类型，则直接传递
            if (!(msg instanceof Message message)) {
                ctx.write(msg, promise);
                return;
            }
            // 执行拦截处理
            Message processedMessage = interceptMessage(ctx, message, connectionId);
            
            // 如果返回null，表示消息被拦截，不继续传递
            if (processedMessage == null) {
                // 完成Promise，表示消息已处理（但不发送）
                promise.setSuccess();
                log.debug("消息被拦截: [连接={}, 类型={}]", 
                        connectionId, message.getMessageType().getSimpleName());
                return;
            }
            // 添加监听器以处理消息发送后的回调
            promise.addListener(future -> {
                boolean success = future.isSuccess();
                // 调用所有适用拦截器的postProcess方法
                invokePostProcess(ctx, message, success, connectionId);
            });
            // 继续处理
            ctx.write(processedMessage, promise);
        } catch (Exception e) {
            // 记录异常并传递给下一个处理器
            log.error("消息拦截器异常: [连接={}], 异常: {}", connectionId, e.getMessage(), e);
            ctx.fireExceptionCaught(e);
        }
    }

    /**
     * 消息拦截处理
     * <p>
     * 在这里实现消息拦截和修改的逻辑
     *
     * @param ctx 通道处理上下文
     * @param message 原始消息
     * @param connectionId 连接ID
     * @return 处理后的消息，如果返回null则表示消息被拦截不继续传递
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    protected Message interceptMessage(ChannelHandlerContext ctx, Message message, String connectionId) {
        Class<?> messageClass = message.getMessageType();
        List<OutboundMessageInterceptor<?>> sortedInterceptors =getSortedInterceptors(messageClass);
        // 执行所有拦截器的preProcess方法
        for (OutboundMessageInterceptor interceptor : sortedInterceptors) {
            try {
                boolean shouldContinue = interceptor.preProcess(ctx, message);
                if (!shouldContinue) {
                    log.debug("消息被拦截器{}拦截: [连接={}, 类型={}]",
                            interceptor.getClass().getSimpleName(),
                            connectionId,
                            message.getMessageType().getSimpleName());
                    return null; // 拦截消息
                }
            } catch (Exception e) {
                log.error("拦截器{}处理异常: [连接={}], 异常: {}",
                        interceptor.getClass().getSimpleName(),
                        connectionId,
                        e.getMessage(),
                        e);
                // 异常情况下继续处理，不中断流程
            }
        }

        // 所有拦截器都允许继续，返回原始消息
        return message;
    }

    /**
     * 调用所有适用拦截器的postProcess方法
     *
     * @param ctx 通道处理上下文
     * @param message 消息对象
     * @param success 是否成功
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void invokePostProcess(ChannelHandlerContext ctx, Message message, boolean success,String connectionId) {
        Class<?> messageClass = message.getMessageType();
        List<OutboundMessageInterceptor<?>> sortedInterceptors =getSortedInterceptors(messageClass);
        // 执行所有拦截器的postProcess方法
        for (OutboundMessageInterceptor interceptor : sortedInterceptors) {
            try {
                interceptor.postProcess(ctx, message, success);
            } catch (Exception e) {
                log.error("拦截器{}后置处理异常: [连接={}], 异常: {}",
                        interceptor.getClass().getSimpleName(),
                        connectionId,
                        e.getMessage(),
                        e);
                // 异常情况下继续处理，不中断流程
            }
        }
    }

    private List<OutboundMessageInterceptor<?>> getSortedInterceptors(Class<?> messageClass){
        // 只查找精确匹配当前消息类型的拦截器
        List<OutboundMessageInterceptor<?>> applicableInterceptors = interceptors.getOrDefault(messageClass, new ArrayList<>());
        // 如果没有适用的拦截器，直接返回
        if (applicableInterceptors.isEmpty()) {
            return new ArrayList<>();
        }
        // 按优先级排序拦截器（优先级高的先执行）
        List<OutboundMessageInterceptor<?>> sortedInterceptors = new ArrayList<>(applicableInterceptors);
        sortedInterceptors.sort(Comparator.comparingInt(OutboundMessageInterceptor::getOrder));
        return sortedInterceptors;
    }
} 