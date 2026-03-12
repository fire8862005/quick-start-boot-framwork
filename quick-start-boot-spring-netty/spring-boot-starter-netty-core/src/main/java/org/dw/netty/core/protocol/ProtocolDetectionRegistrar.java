package org.dw.netty.core.protocol;

import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ProtocolDetectionRegistrar implements ApplicationContextAware, InitializingBean {

    private final ProtocolDetectionRegistry registry;
    private ApplicationContext applicationContext;

    public ProtocolDetectionRegistrar(ProtocolDetectionRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterPropertiesSet() {
        applicationContext.getBeansOfType(ProtocolDetectionStrategy.class).values().forEach(registry::register);

        log.info("Registered {} protocol detection strategies", registry.size());
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator())
                    .append("protocol detection strategies:")
                    .append(System.lineSeparator());
            registry.getStrategies().forEach(strategy -> builder.append(strategy.getName())
                    .append(" -> ")
                    .append(strategy.getClass().getSimpleName())
                    .append(" (order=")
                    .append(strategy.getOrder())
                    .append(')')
                    .append(System.lineSeparator()));
            log.debug(builder.toString());
        }
    }
}
