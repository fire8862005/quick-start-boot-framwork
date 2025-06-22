package org.dw.netty.autoconfigure;

import java.io.InputStream;
import java.security.KeyStore;

import javax.net.ssl.KeyManagerFactory;

import org.dw.netty.config.NettyProperties;
import org.dw.netty.server.NettyServer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.io.ResourceLoader;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

/**
 * @author praying
 * @date 2024/3/17 21:28
 * @description NettyAutoConfiguration
 */
@Configuration
@ConditionalOnProperty(prefix = "netty",name = "enabled",havingValue = "true")
@EnableConfigurationProperties(NettyProperties.class)
@ComponentScan(basePackages = "org.dw.netty")
@RequiredArgsConstructor
public class NettyAutoConfiguration implements ApplicationListener<ContextRefreshedEvent> {

    private final NettyServer nettyServer;
    private final NettyProperties nettyProperties;
    private final ResourceLoader resourceLoader;

    @SneakyThrows
    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        nettyServer.start();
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
} 