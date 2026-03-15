package org.dw.netty.autoconfigure;

import java.io.InputStream;
import java.security.KeyStore;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import javax.net.ssl.KeyManagerFactory;

import org.dw.netty.actuator.health.config.NettyHealthConfiguration;
import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.common.json.NettyMessageJsonSubtypeConfiguration;
import org.dw.netty.core.config.ConnectionConfiguration;
import org.dw.netty.core.config.NettyHandlerConfiguration;
import org.dw.netty.core.config.NettyOutboundHandlerConfiguration;
import org.dw.netty.core.config.NettyServerConfiguration;
import org.dw.netty.core.config.ProtocolDefinitionConfiguration;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.handle.out.OutboundWriteMetricsHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.InboundMessageInterceptionService;
import org.dw.netty.core.message.InboundMessageInterceptorRegistry;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistrar;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistrar;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;
import org.dw.netty.api.message.DefaultNettyMessageService;
import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.core.server.NettyServer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.io.ResourceLoader;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 主自动配置类。
 * <p>
 * 负责导入其他配置类，配置 TLS，以及在 Spring 上下文完成刷新后启动 Netty 服务器。
 */
@Slf4j
@AutoConfiguration
@EnableScheduling
@ConditionalOnProperty(prefix = "netty", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(NettyProperties.class)
@Import({
        NettyMessageJsonSubtypeConfiguration.class,
        NettyServerConfiguration.class,
        ConnectionConfiguration.class,
        NettyHandlerConfiguration.class,
        NettyCodecConfiguration.class,
        NettyOutboundHandlerConfiguration.class,
        ProtocolDefinitionConfiguration.class,
        NettyHealthConfiguration.class
})
public class NettyAutoConfiguration implements ApplicationListener<ContextRefreshedEvent> {

    @Autowired
    private NettyProperties nettyProperties;

    @Autowired
    private ResourceLoader resourceLoader;

    @Autowired
    private ObjectProvider<NettyServer> nettyServerProvider;

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        try {
            if (nettyProperties.isEnabled()) {
                log.info("Spring上下文刷新完成，启动Netty服务器");
                NettyServer nettyServer = nettyServerProvider.getIfAvailable();
                if (nettyServer != null) {
                    nettyServer.start();
                } else {
                    log.warn("未找到NettyServer实例，服务器未启动");
                }
            }
        } catch (Exception e) {
            log.error("启动Netty服务器时发生错误", e);
        }
    }

    @Bean
    @ConditionalOnProperty(prefix = "netty", name = "use-tls", havingValue = "true")
    public SslContext sslContext() throws Exception {
        NettyProperties.Tls tls = nettyProperties.getTls();
        KeyStore keyStore = KeyStore.getInstance("JKS");
        try (InputStream keyStoreStream = resourceLoader.getResource(tls.getKeyStorePath()).getInputStream()) {
            keyStore.load(keyStoreStream, tls.getKeyStorePassword().toCharArray());
        }

        KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagerFactory.init(keyStore, tls.getKeyStorePassword().toCharArray());

        return SslContextBuilder.forServer(keyManagerFactory).build();
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolDefinitionRegistry protocolDefinitionRegistry() {
        return new ProtocolDefinitionRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolDefinitionRegistrar protocolDefinitionRegistrar(
            ProtocolDefinitionRegistry protocolDefinitionRegistry,
            NettyProperties nettyProperties) {
        return new ProtocolDefinitionRegistrar(protocolDefinitionRegistry, nettyProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolRuntimeContext protocolRuntimeContext(
            @Qualifier("businessGroup") EventExecutorGroup businessGroup,
            MessageDispatchPreparationHandler messageDispatchPreparationHandler,
            MessageDispatcherHandler messageDispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            org.dw.netty.common.handle.out.OutboundLoggingHandler outboundLoggingHandler,
            org.dw.netty.common.handle.out.OutboundExceptionHandler outboundExceptionHandler,
            @Autowired(required = false) OutboundWriteMetricsHandler outboundWriteMetricsHandler,
            @Autowired(required = false) OutboundMessageInterceptorHandler outboundMessageInterceptorHandler,
            ProtocolMessageMapperRegistry protocolMessageMapperRegistry) {
        return new ProtocolRuntimeContext(
                businessGroup,
                messageDispatchPreparationHandler,
                messageDispatcherHandler,
                globalExceptionHandler,
                outboundLoggingHandler,
                outboundExceptionHandler,
                outboundWriteMetricsHandler,
                outboundMessageInterceptorHandler,
                protocolMessageMapperRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    public MessageProcessorRegistry messageProcessorRegistry() {
        return new MessageProcessorRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public MessageProcessorRegistrar messageProcessorRegistrar(MessageProcessorRegistry messageProcessorRegistry) {
        return new MessageProcessorRegistrar(messageProcessorRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    public InboundMessageInterceptorRegistry inboundMessageInterceptorRegistry() {
        return new InboundMessageInterceptorRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public InboundMessageInterceptionService inboundMessageInterceptionService(
            InboundMessageInterceptorRegistry inboundMessageInterceptorRegistry,
            @Autowired(required = false) org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new InboundMessageInterceptionService(inboundMessageInterceptorRegistry, nettyRuntimeMetricsRecorder);
    }

    @Bean
    @ConditionalOnMissingBean
    public InboundMessageInterceptorRegistrar inboundMessageInterceptorRegistrar(
            InboundMessageInterceptorRegistry inboundMessageInterceptorRegistry) {
        return new InboundMessageInterceptorRegistrar(inboundMessageInterceptorRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    public MessageDispatchService messageDispatchService(MessageProcessorRegistry messageProcessorRegistry,
                                                         InboundMessageInterceptionService inboundMessageInterceptionService,
                                                         @Autowired(required = false)
                                                         org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new MessageDispatchService(
                messageProcessorRegistry,
                inboundMessageInterceptionService,
                nettyRuntimeMetricsRecorder);
    }

    @Bean
    @ConditionalOnMissingBean(NettyMessageService.class)
    public NettyMessageService nettyMessageService(
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionMessagingService connectionMessagingService,
            ConnectionAliasRegistry connectionAliasRegistry) {
        return new DefaultNettyMessageService(
                connectionRegistrationService,
                connectionMessagingService,
                connectionAliasRegistry);
    }

    @Bean
    @Primary
    @ConditionalOnMissingBean(name = "taskScheduler")
    public ScheduledExecutorService taskScheduler() {
        return Executors.newScheduledThreadPool(1);
    }
}
