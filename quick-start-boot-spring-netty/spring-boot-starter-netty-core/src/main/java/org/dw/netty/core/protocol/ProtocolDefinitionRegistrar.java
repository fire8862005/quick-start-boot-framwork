package org.dw.netty.core.protocol;

import java.util.Map;

import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.common.support.NettyProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议定义注册器。
 * <p>
 * 仅注册当前 `netty.protocol.name` 对应的协议定义，避免未启用协议进入运行时主路径。
 */
@Slf4j
public class ProtocolDefinitionRegistrar implements ApplicationContextAware, InitializingBean {

    private final ProtocolDefinitionRegistry registry;
    private final NettyProperties nettyProperties;
    private ApplicationContext applicationContext;

    public ProtocolDefinitionRegistrar(ProtocolDefinitionRegistry registry, NettyProperties nettyProperties) {
        this.registry = registry;
        this.nettyProperties = nettyProperties;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterPropertiesSet() {
        String selectedProtocol = nettyProperties.getProtocol().getName();
        // 当前 starter 采用静态单协议模式，因此只注册当前 protocol 对应的定义，其他定义不进入主路径。
        applicationContext.getBeansOfType(ProtocolDefinition.class).values().stream()
                .filter(definition -> definition.metadata() != null)
                .filter(definition -> selectedProtocol.equals(definition.metadata().protocolName()))
                .forEach(registry::registerDefinition);

        log.info("Registered {} protocol definitions for protocol={}", registry.size(), selectedProtocol);
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator())
                    .append("protocol definitions:")
                    .append(System.lineSeparator());
            for (Map.Entry<String, ProtocolDefinition> entry : registry.snapshot().entrySet()) {
                builder.append(entry.getKey())
                        .append(" -> ")
                        .append(entry.getValue().getClass().getName())
                        .append(System.lineSeparator());
            }
            log.debug(builder.toString());
        }
    }
}
