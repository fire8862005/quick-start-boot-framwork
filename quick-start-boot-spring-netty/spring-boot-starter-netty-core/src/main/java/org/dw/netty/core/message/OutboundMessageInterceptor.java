package org.dw.netty.core.message;

import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 出站消息拦截器接口
 * <p>
 * 用于在消息发送前后进行拦截处理。实现此接口的类可以对特定类型的出站消息
 * 进行前置处理和后置处理，前置处理可以决定是否继续发送消息，
 * 后置处理可以对发送结果进行处理。
 * <p>
 * 这种机制类似于Spring的AOP，但专门针对Netty的出站消息流程设计。
 *
 * @param <T> 消息类型，必须是Message的子类
 * @author praying
 * @date 2024/06/25
 */
public interface OutboundMessageInterceptor<T extends Message> {

    /**
     * 消息发送前的处理
     * <p>
     * 在消息被编码并发送到网络之前调用。可以在此方法中修改消息内容，
     * 或者通过返回false来阻止消息发送。
     * 
     * @param ctx 通道处理器上下文
     * @param message 待发送的消息
     * @return 如果返回true，则继续消息发送流程；如果返回false，则阻止消息发送
     */
    boolean preProcess(ChannelHandlerContext ctx, T message);
    
    /**
     * 消息发送后的处理
     * <p>
     * 在消息发送完成后调用。可以在此方法中执行一些清理工作，
     * 或者对发送失败的情况进行特殊处理。
     * 
     * @param ctx 通道处理器上下文
     * @param message 已发送的消息
     * @param success 消息是否发送成功
     */
    void postProcess(ChannelHandlerContext ctx, T message, boolean success);
    
    /**
     * 获取此拦截器处理的消息类型
     * <p>
     * 通过此方法，框架可以将消息路由到对应类型的拦截器。
     * 
     * @return 此拦截器处理的消息类型的Class对象
     */
    default Class<T> getMessageType(){
        return ClassUtil.getActualType(this, OutboundMessageInterceptor.class, "T");
    }

    /**
     * 获取拦截器优先级
     * <p>
     * 优先级越高的拦截器越先执行。默认优先级为0。
     *
     * @return 拦截器优先级
     */
    default int getOrder() {
        return 0;
    }
} 