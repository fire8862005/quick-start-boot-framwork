package org.dw.netty.api.processor;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 请求/响应型消息处理器公开基类。
 * <p>
 * 业务侧只需实现核心请求处理逻辑，框架负责上下文属性与自动回包。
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
        try {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(request.getId());
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(request.getMessageType().getSimpleName());
            log.debug("开始处理请求 {} - {}", request.getMessageType().getSimpleName(), request.getId());
            beforeProcess(ctx, request);
            R_RES response = doProcessRequest(ctx, request);
            afterProcess(ctx, request, response);
            log.debug("请求处理完成: {} - {}", request.getMessageType().getSimpleName(), request.getId());
            return response;
        }
        finally {
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_ID).set(null);
            ctx.channel().attr(ChannelAttributes.CURRENT_MESSAGE_TYPE).set(null);
        }
    }

    protected void beforeProcess(ChannelHandlerContext ctx, T_REQ request) {
    }

    protected abstract R_RES doProcessRequest(ChannelHandlerContext ctx, T_REQ request);

    protected void afterProcess(ChannelHandlerContext ctx, T_REQ request, R_RES response) {
    }

}
