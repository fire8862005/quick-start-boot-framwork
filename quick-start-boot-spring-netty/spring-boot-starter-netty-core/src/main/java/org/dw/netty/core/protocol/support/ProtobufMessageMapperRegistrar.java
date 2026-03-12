package org.dw.netty.core.protocol.support;

import java.util.Map;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

/**
 * Protobuf 消息映射注册器。
 * <p>
 * 在容器初始化完成后统一扫描并注册所有 {@link ProtobufMessageMapper}，
 * 让运行时映射选择逻辑与 Spring Bean 扫描解耦。
 */
@Slf4j
public class ProtobufMessageMapperRegistrar implements ApplicationContextAware, InitializingBean {

    private final ProtobufMessageMapperRegistry registry;
    private ApplicationContext applicationContext;

    public ProtobufMessageMapperRegistrar(ProtobufMessageMapperRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 扫描并注册所有 Protobuf 消息映射器。
     */
    @Override
    public void afterPropertiesSet() {
        applicationContext.getBeansOfType(ProtobufMessageMapper.class).values().forEach(registry::register);

        log.info("Registered {} protobuf message mappers", registry.size());
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator())
                    .append("protobuf message mappers:")
                    .append(System.lineSeparator());
            for (Map.Entry<String, java.util.List<ProtobufMessageMapper<?, ?>>> entry : registry.snapshot().entrySet()) {
                for (ProtobufMessageMapper<?, ?> mapper : entry.getValue()) {
                    builder.append(entry.getKey())
                            .append(" -> ")
                            .append(mapper.getClass().getSimpleName())
                            .append(" (order=")
                            .append(mapper.getOrder())
                            .append(')')
                            .append(System.lineSeparator());
                }
            }
            log.debug(builder.toString());
        }
    }
}
