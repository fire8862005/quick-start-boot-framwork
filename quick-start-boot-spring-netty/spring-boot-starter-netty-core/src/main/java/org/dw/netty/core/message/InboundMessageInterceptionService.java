package org.dw.netty.core.message;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.message.Message;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 入站统一预处理执行器。
 * <p>
 * 在统一 {@link Message} 形成后、按类型分发前，同步串行执行所有适用钩子。
 */
@Slf4j
public class InboundMessageInterceptionService {

    private final InboundMessageInterceptorRegistry registry;
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public InboundMessageInterceptionService(InboundMessageInterceptorRegistry registry) {
        this(registry, null);
    }

    public InboundMessageInterceptionService(InboundMessageInterceptorRegistry registry,
                                             NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.registry = registry;
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
    }

    /**
     * 执行统一入站预处理链，并返回最终消息。
     */
    public Message intercept(ChannelHandlerContext ctx, Message message) throws Exception {
        if (message == null) {
            throw new IllegalArgumentException("message must not be null");
        }

        Message current = message;
        for (InboundMessageInterceptorDelegate interceptor : registry.orderedInterceptors()) {
            Class<? extends Message> currentType = resolveMessageType(current);
            if (!interceptor.messageType().isAssignableFrom(currentType)) {
                continue;
            }

            try {
                if (!interceptor.supports(ctx, current)) {
                    continue;
                }
                // 只有 supports 返回 true 的拦截器才真正执行，避免泛型匹配后还做无意义工作。
                recordInboundInterceptor(ctx, interceptor, currentType);
                Message next = interceptor.intercept(ctx, current);
                if (next == null) {
                    throw new IllegalStateException("Inbound interceptor must not return null: " + interceptor.name());
                }
                current = next;
            } catch (Exception ex) {
                recordInboundInterceptorFailure(ctx, interceptor, currentType);
                if (interceptor.failurePolicy() == InboundInterceptorFailurePolicy.CONTINUE) {
                    // CONTINUE 表示记录失败但不阻断分发，常用于审计、打点等非强制拦截器。
                    Message finalCurrent = current;
                    MdcUtils.withContext(ctx, () -> log.warn(
                            "入站预处理钩子执行失败但继续分发: interceptor={}, messageType={}, messageId={}, reason={}",
                            interceptor.name(),
                            currentType.getSimpleName(),
                            finalCurrent.getId(),
                            ex.getMessage(),
                            ex));
                    continue;
                }
                Message finalCurrent = current;
                // BLOCK 策略则把异常原样抛回上游，交给统一异常处理链决定是否回包或断连。
                MdcUtils.withContext(ctx, () -> log.warn(
                        "入站预处理钩子执行失败并阻断分发: interceptor={}, messageType={}, messageId={}, reason={}",
                        interceptor.name(),
                        currentType.getSimpleName(),
                        finalCurrent.getId(),
                        ex.getMessage(),
                        ex));
                throw ex;
            }
        }
        return current;
    }

    private void recordInboundInterceptor(ChannelHandlerContext ctx,
                                          InboundMessageInterceptorDelegate interceptor,
                                          Class<? extends Message> messageType) {
        if (nettyRuntimeMetricsRecorder == null) {
            return;
        }
        nettyRuntimeMetricsRecorder.recordInboundInterceptor(
                resolveProtocol(ctx),
                interceptor.name(),
                messageType.getSimpleName());
    }

    private void recordInboundInterceptorFailure(ChannelHandlerContext ctx,
                                                 InboundMessageInterceptorDelegate interceptor,
                                                 Class<? extends Message> messageType) {
        if (nettyRuntimeMetricsRecorder == null) {
            return;
        }
        nettyRuntimeMetricsRecorder.recordInboundInterceptorFailure(
                resolveProtocol(ctx),
                interceptor.name(),
                messageType.getSimpleName(),
                interceptor.failurePolicy().name());
    }

    private String resolveProtocol(ChannelHandlerContext ctx) {
        return ctx.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
    }

    private Class<? extends Message> resolveMessageType(Message message) {
        return message.getMessageType() == null ? message.getClass() : message.getMessageType();
    }
}
