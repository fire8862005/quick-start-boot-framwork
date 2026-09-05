package org.dw.netty.api.processor;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.Message;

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
    public R_RES processRequest(MessageContext context, T_REQ request) {
        log.debug("开始处理请求 {} - {}", request.getMessageType().getSimpleName(), request.getId());
        beforeProcess(context, request);
        R_RES response = doProcessRequest(context, request);
        afterProcess(context, request, response);
        log.debug("请求处理完成: {} - {}", request.getMessageType().getSimpleName(), request.getId());
        return response;
    }

    protected void beforeProcess(MessageContext context, T_REQ request) {
    }

    protected abstract R_RES doProcessRequest(MessageContext context, T_REQ request);

    protected void afterProcess(MessageContext context, T_REQ request, R_RES response) {
    }

}
