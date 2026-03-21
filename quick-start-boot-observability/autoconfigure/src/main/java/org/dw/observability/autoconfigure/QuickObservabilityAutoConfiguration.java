package org.dw.observability.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 平台级公共可观测性自动装配。
 */
@AutoConfiguration
@EnableConfigurationProperties(QuickObservabilityProperties.class)
@ConditionalOnClass({MeterRegistry.class, ObservationRegistry.class})
@ConditionalOnProperty(prefix = "quick.observability", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickObservabilityAutoConfiguration {

    /**
     * 当业务方未显式提供指标注册表时，退回到轻量级 SimpleMeterRegistry，
     * 这样领域模块依然可以安全注册指标，不会因为缺少监控基础设施直接启动失败。
     */
    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    public MeterRegistry simpleMeterRegistry() {
        return new SimpleMeterRegistry();
    }

    /**
     * 当业务方未显式提供 ObservationRegistry 时，提供一个默认实例，
     * 让领域模块可以统一挂接 Observation。
     */
    @Bean
    @ConditionalOnMissingBean(ObservationRegistry.class)
    public ObservationRegistry observationRegistry() {
        return ObservationRegistry.create();
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickMdcSupport quickMdcSupport(QuickObservabilityProperties properties) {
        return new QuickMdcSupport(properties.isLogCorrelationEnabled());
    }
}
