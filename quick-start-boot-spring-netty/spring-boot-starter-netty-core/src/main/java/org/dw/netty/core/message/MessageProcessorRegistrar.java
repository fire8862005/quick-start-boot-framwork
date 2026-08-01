package org.dw.netty.core.message;

import java.util.Map;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.processor.CommandProcessor;
import org.dw.netty.api.processor.MessageProcessor;
import org.dw.netty.api.processor.RequestProcessor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MessageProcessorRegistrar implements ApplicationContextAware, InitializingBean {

    private final MessageProcessorRegistry registry;

    private ApplicationContext applicationContext;

    public MessageProcessorRegistrar(MessageProcessorRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterPropertiesSet() {
        // 先注册 request / command，再注册其他 MessageProcessor，
        // 这样日志里能更清晰地区分处理器类型。
        applicationContext.getBeansOfType(CommandProcessor.class).values().forEach(registry::register);
        applicationContext.getBeansOfType(RequestProcessor.class).values().forEach(registry::register);
        applicationContext.getBeansOfType(MessageProcessor.class)
            .values()
            .stream()
            .filter(processor -> !(processor instanceof CommandProcessor) && !(processor instanceof RequestProcessor))
            .forEach(registry::register);

        log.info("Registered {} message processors", registry.size());
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator()).append("message processors:")
                .append(System.lineSeparator());
            for (Map.Entry<Class<? extends Message>, MessageProcessor<?>> entry : registry.snapshot().entrySet()) {
                builder.append(entry.getKey().getSimpleName())
                    .append(" -> ")
                    .append(entry.getValue().getClass().getSimpleName())
                    .append(System.lineSeparator());
            }
            log.debug(builder.toString());
        }
    }

}
