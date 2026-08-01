package org.dw.netty.core.protocol.support;

import java.util.Map;

import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.api.protocol.ProtocolMessageMapperRegistry;
import org.dw.netty.common.support.NettyProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import lombok.extern.slf4j.Slf4j;

/**
 * 统一协议消息映射注册器。
 * <p>
 * 仅注册当前 `netty.protocol.name` 对应协议的映射器，避免无关协议映射器进入主路径。
 */
@Slf4j
public class ProtocolMessageMapperRegistrar implements ApplicationContextAware, InitializingBean {

    private final ProtocolMessageMapperRegistry registry;

    private final NettyProperties nettyProperties;

    private ApplicationContext applicationContext;

    public ProtocolMessageMapperRegistrar(ProtocolMessageMapperRegistry registry, NettyProperties nettyProperties) {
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
        applicationContext.getBeansOfType(ProtocolMessageMapper.class)
            .values()
            .stream()
            .filter(mapper -> selectedProtocol.equals(mapper.protocolName()))
            .forEach(registry::register);

        log.info("Registered {} protocol message mappers for protocol={}", registry.size(), selectedProtocol);
        if (log.isDebugEnabled()) {
            StringBuilder builder = new StringBuilder(System.lineSeparator()).append("protocol message mappers:")
                .append(System.lineSeparator());
            for (Map.Entry<String, Map<String, java.util.List<ProtocolMessageMapper<?, ?>>>> protocolEntry : registry
                .snapshot()
                .entrySet()) {
                for (Map.Entry<String, java.util.List<ProtocolMessageMapper<?, ?>>> mapperEntry : protocolEntry
                    .getValue()
                    .entrySet()) {
                    for (ProtocolMessageMapper<?, ?> mapper : mapperEntry.getValue()) {
                        builder.append(protocolEntry.getKey())
                            .append(" / ")
                            .append(mapperEntry.getKey())
                            .append(" -> ")
                            .append(mapper.getClass().getSimpleName())
                            .append(" (order=")
                            .append(mapper.getOrder())
                            .append(')')
                            .append(System.lineSeparator());
                    }
                }
            }
            log.debug(builder.toString());
        }
    }

}
