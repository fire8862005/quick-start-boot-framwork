package org.dw.reliablemessage.core.listener;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.context.ApplicationContext;

/**
 * 接口 Bean 监听器调用器。
 */
public class HandlerBeanListenerInvoker implements ListenerInvoker {

    private final ApplicationContext applicationContext;

    private final String beanName;

    public HandlerBeanListenerInvoker(ApplicationContext applicationContext, String beanName) {
        this.applicationContext = applicationContext;
        this.beanName = beanName;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void invoke(ReliableMessage<?> message) throws Exception {
        ReliableMessageHandler<?> handler = applicationContext.getBean(beanName, ReliableMessageHandler.class);
        ((ReliableMessageHandler<Object>) handler).handle((ReliableMessage<Object>) message);
    }

}
