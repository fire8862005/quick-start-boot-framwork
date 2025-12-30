package org.dw.netty.core.message;


import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.message.Message;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 请求-响应处理器抽象基类，提供通用的请求处理和响应生成逻辑
 * <p>
 * 此类实现了{@link RequestProcessor}接口，适用于处理需要自动回复的消息。
 * 框架会自动将返回的响应消息发送回客户端。
 * <p>
 * 特性：
 * - 自动推断消息类型，无需手动实现getMessageType()
 * - 提供完整的消息处理生命周期钩子
 * - 内置异常处理，区分业务异常和系统异常
 * - 自动发送响应消息
 * <p>
 * 使用此类时，只需实现doProcessRequest()方法，返回响应消息即可。
 * 对于业务异常场景，可以抛出{@link BaseException}，系统会自动处理。
 *
 * @author praying
 * @date 2024/6/25
 * @param <T_REQ> 请求消息类型
 * @param <R_RES> 响应消息类型
 */
@Slf4j
public abstract class AbstractRequestProcessor<T_REQ extends Message, R_RES extends Message>
        implements RequestProcessor<T_REQ, R_RES> {

    @Override
    public Class<T_REQ> getMessageType() {
        return ClassUtil.getActualType(this, AbstractRequestProcessor.class, "T_REQ");
    }

    @Override
    public R_RES processRequest(ChannelHandlerContext ctx, T_REQ request) {
        // 设置当前消息信息，帮助异常处理器识别消息上下文
        try {
            // 只存储消息ID和类型，而不是整个消息对象
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(request.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(request.getMessageType().getSimpleName());
            
            log.debug("开始处理请求 {} - {}", request.getMessageType().getSimpleName(), request.getId());

            // 前置处理
            beforeProcess(ctx, request);

            // 核心业务处理
            R_RES response = doProcessRequest(ctx, request);

            // 后置处理
            afterProcess(ctx, request, response);

            log.debug("请求处理完成: {} - {}", request.getMessageType().getSimpleName(), request.getId());

            return response;
        } finally {
            // 清除当前消息属性 - 使用set(null)替代remove()
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
        // 不捕获异常，让异常自然传播到GlobalExceptionHandler
    }

    /**
     * 前置处理钩子
     * <p>
     * 在核心业务处理之前执行，可以用于参数校验、权限检查等
     *
     * @param ctx 通道上下文
     * @param request 请求消息
     */
    protected void beforeProcess(ChannelHandlerContext ctx, T_REQ request) {
        // 子类可以重写此方法
    }

    /**
     * 核心业务处理方法，由子类实现
     * <p>
     * 实现具体的业务逻辑，并返回响应消息
     *
     * @param ctx 通道上下文
     * @param request 请求消息
     * @return 响应消息
     */
    protected abstract R_RES doProcessRequest(ChannelHandlerContext ctx, T_REQ request);

    /**
     * 后置处理钩子
     * <p>
     * 在核心业务处理之后执行，可以用于资源清理、日志记录等
     *
     * @param ctx 通道上下文
     * @param request 请求消息
     * @param response 响应消息
     */
    protected void afterProcess(ChannelHandlerContext ctx, T_REQ request, R_RES response) {
        // 子类可以重写此方法
    }
} 