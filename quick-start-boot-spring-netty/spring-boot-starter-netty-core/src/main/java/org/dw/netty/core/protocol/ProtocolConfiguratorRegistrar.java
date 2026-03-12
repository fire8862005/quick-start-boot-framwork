package org.dw.netty.core.protocol;

import java.util.Map;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议配置器注册器。
 * <p>
 * 负责在 Spring 容器完成初始化后，统一收集并注册所有 {@link ProtocolPipelineConfigurator}。
 * 这样可以让 {@link ProtocolConfiguratorFactory} 只关注“创建配置器”，
 * 避免再次承担 Bean 注册职责。
 */
@Slf4j
public class ProtocolConfiguratorRegistrar implements ApplicationContextAware, InitializingBean {

    private final ProtocolConfiguratorRegistry registry;
    private ApplicationContext applicationContext;

    public ProtocolConfiguratorRegistrar(ProtocolConfiguratorRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 扫描容器中的协议配置器并完成统一注册。
     */
    @Override
    public void afterPropertiesSet() {
        applicationContext.getBeansOfType(ProtocolPipelineConfigurator.class).values()
                .forEach(configurator -> registry.registerConfigurator(configurator.getProtocolName(), configurator));

        log.info("Registered {} protocol configurators", registry.size());
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator())
                    .append("protocol configurators:")
                    .append(System.lineSeparator());
            for (Map.Entry<String, ProtocolPipelineConfigurator> entry : registry.snapshot().entrySet()) {
                builder.append(entry.getKey())
                        .append(" -> ")
                        .append(entry.getValue().getClass().getSimpleName())
                        .append(System.lineSeparator());
            }
            log.debug(builder.toString());
        }
    }
}
