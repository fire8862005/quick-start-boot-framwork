package org.dw.ai.evaluation.autoconfigure;

import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.InMemoryAgentEvaluationService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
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
            return eventListener;
        }
        return event -> {
        };
    }

}
