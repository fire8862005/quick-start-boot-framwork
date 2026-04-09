package org.dw.ai.evaluation.autoconfigure;

import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.InMemoryAgentEvaluationService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 评测与 prompt trace 自动装配。
 */
@AutoConfiguration
@EnableConfigurationProperties(QuickAiEvaluationProperties.class)
public class QuickAiEvaluationAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AgentEvaluationService.class)
    public InMemoryAgentEvaluationService inMemoryAgentEvaluationService(QuickAiEvaluationProperties properties) {
        return new InMemoryAgentEvaluationService(properties.getMaxPromptTraces());
    }

    @Bean
    @ConditionalOnMissingBean(name = "agentEvaluationEventListener")
    public AgentEventListener agentEvaluationEventListener(ObjectProvider<AgentEvaluationService> serviceProvider) {
        AgentEvaluationService service = serviceProvider.getIfAvailable();
        if (service instanceof AgentEventListener eventListener) {
            return eventListener::onEvent;
        }
        return event -> {
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "agentEvaluationStreamListener")
    public AgentStreamListener agentEvaluationStreamListener(ObjectProvider<AgentEvaluationService> serviceProvider) {
        AgentEvaluationService service = serviceProvider.getIfAvailable();
        if (service instanceof AgentStreamListener streamListener) {
            return streamListener::onEvent;
        }
        return event -> {
        };
    }

    @Bean
    @ConditionalOnBean(AgentStreamSubscriptionRegistry.class)
    @ConditionalOnMissingBean(name = "agentEvaluationStreamSubscription")
    public AutoCloseable agentEvaluationStreamSubscription(AgentStreamSubscriptionRegistry subscriptionRegistry,
                                                           AgentStreamListener agentEvaluationStreamListener) {
        /*
         * 评测 starter 在启动时把自己的流监听器挂到统一流总线，
         * 这样 summary/prompt trace 之外的 token、tool、延迟统计也能跟上 Phase2 事件模型。
         */
        return subscriptionRegistry.registerListener(event -> true, agentEvaluationStreamListener);
    }

}
