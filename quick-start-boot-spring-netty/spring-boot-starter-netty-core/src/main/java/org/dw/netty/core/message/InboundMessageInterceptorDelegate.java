package org.dw.netty.core.message;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.springframework.core.Ordered;

import io.netty.channel.ChannelHandlerContext;

/**
 * 入站统一预处理内部代理接口。
 * <p>
 * 由框架在注册期把公开 SPI 适配成内部统一模型，供注册表和执行器使用。
 */
public interface InboundMessageInterceptorDelegate extends Ordered {

    /**
     * 当前钩子的唯一展示名称。
     */
    String name();

    /**
     * 当前钩子声明关注的消息类型。
     */
    Class<? extends Message> messageType();

    /**
     * 判断当前消息是否需要执行该钩子。
     */
    boolean supports(ChannelHandlerContext ctx, Message message) throws Exception;

    /**
     * 执行统一入站预处理。
     */
    Message intercept(ChannelHandlerContext ctx, Message message) throws Exception;

    /**
     * 当前钩子失败后的处理策略。
     */
    InboundInterceptorFailurePolicy failurePolicy();

}
