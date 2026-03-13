package org.dw.netty.autoconfigure;

import java.util.Map;

import org.dw.netty.api.inbound.InboundMessageInterceptor;
import org.dw.netty.common.message.Message;
import org.dw.netty.core.message.InboundInterceptorFailurePolicy;
import org.dw.netty.core.message.InboundMessageInterceptorDelegate;
import org.dw.netty.core.message.InboundMessageInterceptorRegistry;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 入站统一预处理钩子注册器。
 * <p>
 * 在 Spring 上下文完成后扫描所有公开 SPI 实现，并适配为框架内部统一模型。
 */
@Slf4j
public class InboundMessageInterceptorRegistrar implements ApplicationContextAware, InitializingBean {

    private final InboundMessageInterceptorRegistry registry;
    private ApplicationContext applicationContext;

    public InboundMessageInterceptorRegistrar(InboundMessageInterceptorRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterPropertiesSet() {
        Map<String, InboundMessageInterceptor> interceptors =
                applicationContext.getBeansOfType(InboundMessageInterceptor.class);
        interceptors.forEach((beanName, interceptor) ->
                registry.register(new ApiInboundMessageInterceptorAdapter(beanName, interceptor)));

        log.info("Registered {} inbound message interceptors", registry.size());
        if (log.isDebugEnabled() && registry.size() > 0) {
            registry.snapshot().forEach((messageType, delegates) ->
                    delegates.forEach(delegate -> log.debug("inbound interceptors: {} -> {}",
                            messageType.getSimpleName(),
                            delegate.name())));
        }
    }

    /**
     * 把公开 SPI 适配为框架内部统一模型。
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class ApiInboundMessageInterceptorAdapter implements InboundMessageInterceptorDelegate {

        private final String beanName;
        private final InboundMessageInterceptor delegate;

        private ApiInboundMessageInterceptorAdapter(String beanName, InboundMessageInterceptor delegate) {
            this.beanName = beanName;
            this.delegate = delegate;
        }

        @Override
        public String name() {
            return beanName;
        }

        @Override
        public Class<? extends Message> messageType() {
            return delegate.getMessageType();
        }

        @Override
        public boolean supports(ChannelHandlerContext ctx, Message message) throws Exception {
            return delegate.supports(ctx, message);
        }

        @Override
        public Message intercept(ChannelHandlerContext ctx, Message message) throws Exception {
            return (Message) delegate.intercept(ctx, message);
        }

        @Override
        public InboundInterceptorFailurePolicy failurePolicy() {
            return InboundInterceptorFailurePolicy.valueOf(delegate.failurePolicy().name());
        }

        @Override
        public int getOrder() {
            return delegate.getOrder();
        }
    }
}
