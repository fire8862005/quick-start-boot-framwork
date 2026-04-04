package org.dw.ai.observability.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.observability.AgentMetricsObserver;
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

}
