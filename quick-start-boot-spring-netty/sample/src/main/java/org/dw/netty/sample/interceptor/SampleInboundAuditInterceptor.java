package org.dw.netty.sample.interceptor;

import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.inbound.InboundMessageInterceptor;
import org.dw.netty.api.message.Message;
import org.dw.netty.sample.service.SampleInboundAuditService;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;

/**
 * 示例统一入站审计拦截器。
 * <p>
 * 用于演示应用层如何在“统一 Message 形成后、按类型分发前”执行统一审计逻辑。
 * 这里选择 `CONTINUE` 策略，表示审计失败不会阻断后续业务处理。
 */
@Component
@RequiredArgsConstructor
public class SampleInboundAuditInterceptor implements InboundMessageInterceptor<Message> {

    private final SampleInboundAuditService sampleInboundAuditService;

    @Override
    public Class<Message> getMessageType() {
        return Message.class;
    }

    @Override
    public Message intercept(ChannelHandlerContext ctx, Message message) {
        sampleInboundAuditService.record(ctx, message);
        return message;
    }

    @Override
    public InboundInterceptorFailurePolicy failurePolicy() {
        return InboundInterceptorFailurePolicy.CONTINUE;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }
}
