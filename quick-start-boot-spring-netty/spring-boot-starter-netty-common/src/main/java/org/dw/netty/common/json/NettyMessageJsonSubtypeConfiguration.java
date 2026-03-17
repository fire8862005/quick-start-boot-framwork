package org.dw.netty.common.json;

import org.dw.netty.common.support.NettyProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

/**
 * Netty JSON 多态子类型自动配置。
 * <p>
 * 该配置只负责补充 Netty {@code Message} 体系的命名子类型，
 * 不再承载任何通用 Jackson 序列化/反序列化配置。
 */
@Configuration(proxyBeanMethods = false)
public class NettyMessageJsonSubtypeConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "nettyMessageJsonSubtypeRegistrar")
    public JsonSubtypeRegistrar nettyMessageJsonSubtypeRegistrar(NettyProperties nettyProperties) {
        // 把 Netty Message 体系的多态注册委托给 quick-start-boot-json，
        // 避免 Netty 模块自己再维护一套 Jackson 多态基础设施。
        return new NettyMessageJsonSubtypeRegistrar(nettyProperties);
    }
}
