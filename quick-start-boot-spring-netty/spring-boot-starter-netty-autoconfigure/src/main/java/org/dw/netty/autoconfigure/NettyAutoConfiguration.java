package org.dw.netty.autoconfigure;

import java.io.InputStream;
import java.security.KeyStore;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import javax.net.ssl.KeyManagerFactory;

import org.dw.netty.actuator.health.config.NettyHealthConfiguration;
import org.dw.netty.common.config.NettyCodecConfiguration;
import org.dw.netty.common.config.NettyJacksonConfiguration;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.config.ConnectionConfiguration;
import org.dw.netty.core.config.LoadBalancerConfiguration;
import org.dw.netty.core.config.NettyHandlerConfiguration;
import org.dw.netty.core.config.NettyOutboundHandlerConfiguration;
import org.dw.netty.core.config.NettyServerConfiguration;
import org.dw.netty.core.config.ProtocolConfiguratorConfiguration;
import org.dw.netty.core.config.ProtocolDetectionConfiguration;
import org.dw.netty.core.message.MessageProcessorRegistryCenter;
import org.dw.netty.core.server.NettyServer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.io.ResourceLoader;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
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
 * 5. 协议检测（可选的高级功能）
 * 6. 负载均衡配置（最后加载，避免循环依赖）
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
     * 导入负载均衡配置
     * 单独导入，确保在其他所有配置加载完成后再加载，避免循环依赖
     */
    @Configuration
    @Import(LoadBalancerConfiguration.class)
    public static class LoadBalancerImportConfiguration {
        // 空配置类，仅用于控制导入顺序
    }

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
     * 消息处理器注册表
     * <p>
     * 负责管理和发现所有的消息处理器，与MessageDispatcherHandler配合使用
     * 遵循单一职责原则，Registry专注于处理器注册和管理
     */
    @Bean
    @ConditionalOnMissingBean
    public MessageProcessorRegistryCenter messageHandlerRegistry() {
        return new MessageProcessorRegistryCenter();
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