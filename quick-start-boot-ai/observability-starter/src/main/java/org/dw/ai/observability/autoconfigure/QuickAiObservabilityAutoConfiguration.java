package org.dw.ai.observability.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.observability.AgentMetricsObserver;
import org.dw.ai.observability.AgentStreamMetricsObserver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * AI 可观测性自动装配。
 */
@AutoConfiguration
@ConditionalOnBean(MeterRegistry.class)
public class QuickAiObservabilityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "agentMetricsObserver")
    public AgentEventListener agentMetricsObserver(MeterRegistry meterRegistry) {
        return new AgentMetricsObserver(meterRegistry);
    }

    @Bean
    @ConditionalOnMissingBean(name = "agentStreamMetricsObserver")
    public AgentStreamListener agentStreamMetricsObserver(MeterRegistry meterRegistry) {
        return new AgentStreamMetricsObserver(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(AgentStreamSubscriptionRegistry.class)
    @ConditionalOnMissingBean(name = "agentStreamMetricsSubscription")
    public AutoCloseable agentStreamMetricsSubscription(AgentStreamSubscriptionRegistry subscriptionRegistry,
                                                        AgentStreamListener agentStreamMetricsObserver) {
        /*
         * 可观测 starter 不直接依赖具体总线实现，只要容器里有流订阅注册表，
         * 就在启动时把指标监听器挂进去，并把订阅句柄交给 Spring 托管，停机时自动 close。
         */
        return subscriptionRegistry.registerListener(event -> true, agentStreamMetricsObserver);
    }

}
