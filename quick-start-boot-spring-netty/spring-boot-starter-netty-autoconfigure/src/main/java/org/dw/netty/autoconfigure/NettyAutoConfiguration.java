package org.dw.netty.autoconfigure;

import java.io.InputStream;
import java.security.KeyStore;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import javax.net.ssl.KeyManagerFactory;

import org.dw.netty.actuator.health.config.NettyHealthConfiguration;
import org.dw.netty.api.message.DefaultNettyMessageService;
import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.config.NettyJacksonConfiguration;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.config.ConnectionConfiguration;
import org.dw.netty.core.config.NettyHandlerConfiguration;
import org.dw.netty.core.config.NettyOutboundHandlerConfiguration;
import org.dw.netty.core.config.NettyServerConfiguration;
import org.dw.netty.core.config.ProtocolConfiguratorConfiguration;
import org.dw.netty.core.config.ProtocolDetectionConfiguration;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistrar;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.dw.netty.core.protocol.ProtocolConfiguratorFactory;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistrar;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionRegistrar;
import org.dw.netty.core.protocol.ProtocolDetectionRegistry;
import org.dw.netty.core.protocol.strategy.DefaultCompositeProtocolDetectionStrategy;
import org.dw.netty.core.protocol.support.ProtobufMessageMapperRegistry;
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
 * Netty主自动配置类
 * <p>
 * 负责导入其他配置类，配置TLS，以及启动Netty服务器。
 * 配置类按照加载顺序排列：
 * 1. 属性配置类（NettyProperties）
 * 2. Jackson配置（序列化先于通信组件配置）
 * 3. 服务器基础组件（必要的连接、线程模型等）
 * 4. 处理器组件（入站和出站Handlers）
 * 5. 协议检测（可选扩展）
 * 6. 健康检查配置
 *
 * @author praying
 * @date 2024/3/17 21:28
 */
@Slf4j
@AutoConfiguration
@EnableScheduling
@ConditionalOnProperty(prefix = "netty", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(NettyProperties.class)
@Import({
        // 1. Jackson配置（序列化/反序列化）
        NettyJacksonConfiguration.class,

        // 2. 服务器配置（核心组件）
        NettyServerConfiguration.class,

        // 4. 处理器配置（按照处理链顺序）
        ConnectionConfiguration.class,
        NettyHandlerConfiguration.class,
        NettyCodecConfiguration.class,
        NettyOutboundHandlerConfiguration.class,

        // 5. 协议检测配置
        ProtocolDetectionConfiguration.class,
        
        // 6. 协议模块配置
        ProtocolConfiguratorConfiguration.class,

        // 6. 健康检查配置
        NettyHealthConfiguration.class

})
public class NettyAutoConfiguration implements ApplicationListener<ContextRefreshedEvent> {

    @Autowired
    private NettyProperties nettyProperties;
    
    @Autowired
    private ResourceLoader resourceLoader;
    
    // 使用ObjectProvider延迟获取NettyServer，打破循环依赖
    @Autowired
    private ObjectProvider<NettyServer> nettyServerProvider;
    

    /**
     * 在Spring上下文刷新完成后启动Netty服务器
     */
    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        try {
            if (nettyProperties.isEnabled()) {
                log.info("Spring上下文刷新完成，启动Netty服务器");
                // 延迟获取NettyServer实例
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

    /**
     * 配置TLS/SSL上下文
     * <p>
     * 只有在netty.use-tls=true时才会创建
     */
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
    
        /**
     * 创建协议配置器注册表。
     * <p>
     * starter 入口需要显式提供该基础设施 Bean，避免依赖业务工程额外组件扫描。
     */
    @Bean
    @ConditionalOnMissingBean
    public ProtocolConfiguratorRegistry protocolConfiguratorRegistry() {
        return new ProtocolConfiguratorRegistry();
    }

    /**
     * 创建协议检测注册表。
     * <p>
     * 即使未开启动态探测，也保持协议基础设施 Bean 可注入，避免运行时缺少装配依赖。
     */
    @Bean
    @ConditionalOnMissingBean
    public ProtocolDetectionRegistry protocolDetectionRegistry() {
        return new ProtocolDetectionRegistry();
    }

    /**
     * 创建协议检测注册器。
     */
    @Bean
    @ConditionalOnMissingBean
    public ProtocolDetectionRegistrar protocolDetectionRegistrar(ProtocolDetectionRegistry protocolDetectionRegistry) {
        return new ProtocolDetectionRegistrar(protocolDetectionRegistry);
    }

    /**
     * 创建组合协议探测策略。
     */
    @Bean
    @ConditionalOnMissingBean(CompositeProtocolDetectionStrategy.class)
    public CompositeProtocolDetectionStrategy compositeProtocolDetectionStrategy(
            ProtocolDetectionRegistry protocolDetectionRegistry) {
        return new DefaultCompositeProtocolDetectionStrategy(protocolDetectionRegistry);
    }

    /**
     * 创建协议配置器工厂。
     * <p>
     * 框架通过该工厂把协议特定编解码链与统一业务分发链拼装起来。
     */
    @Bean
    @ConditionalOnMissingBean
    public ProtocolConfiguratorFactory protocolConfiguratorFactory(
            @Qualifier("businessGroup") EventExecutorGroup businessGroup,
            MessageDispatcherHandler messageDispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundExceptionHandler outboundExceptionHandler,
            @Autowired(required = false) OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
        return new ProtocolConfiguratorFactory(
                businessGroup,
                messageDispatcherHandler,
                globalExceptionHandler,
                outboundLoggingHandler,
                outboundExceptionHandler,
                outboundMessageInterceptorHandler);
    }

    /**
     * 创建 Protobuf 入站业务消息转换器。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtobufToMessageConverter protobufToMessageConverter(
            ProtobufMessageMapperRegistry protobufMessageMapperRegistry) {
        return new ProtobufToMessageConverter(protobufMessageMapperRegistry);
    }

    /**
     * 消息处理器注册表。
     * <p>
     * 负责管理和发现所有的消息处理器，与 MessageDispatcherHandler 配合使用。
     */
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
    public MessageDispatchService messageDispatchService(MessageProcessorRegistry messageProcessorRegistry) {
        return new MessageDispatchService(messageProcessorRegistry);
    }

    /**
     * 创建 Netty 消息服务。
     * <p>
     * starter 入口显式装配统一消息服务，业务工程无需再扫描 API 模块中的实现类。
     */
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
    @ConditionalOnMissingBean
    public ProtocolConfiguratorRegistrar protocolConfiguratorRegistrar(
            ProtocolConfiguratorRegistry protocolConfiguratorRegistry) {
        return new ProtocolConfiguratorRegistrar(protocolConfiguratorRegistry);
    }

    /**
     * 创建任务调度器
     * <p>
     * 专用于Spring的@Scheduled任务调度，避免与Netty的线程组冲突
     */
    @Bean
    @Primary
    @ConditionalOnMissingBean(name = "taskScheduler")
    public ScheduledExecutorService taskScheduler() {
        return Executors.newScheduledThreadPool(1);
    }
} 
