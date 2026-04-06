package org.dw.ai.web.autoconfigure;

import java.util.concurrent.Executor;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.core.observer.CompositeAgentObserver;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.controller.QuickAiEvaluationController;
import org.dw.ai.web.controller.QuickAiSseController;
import org.dw.ai.web.controller.QuickAiWebController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * Web 模板自动装配。
 */
@AutoConfiguration
@EnableConfigurationProperties(QuickAiWebProperties.class)
@ConditionalOnClass(DispatcherServlet.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "quick.ai.web", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickAiWebAutoConfiguration {

    @Bean(name = "quickAiWebSseExecutor")
    @ConditionalOnMissingBean(name = "quickAiWebSseExecutor")
    public Executor quickAiWebSseExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("quick-ai-sse-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    @Bean
    @ConditionalOnBean(AgentGateway.class)
    @ConditionalOnMissingBean
    public QuickAiWebController quickAiWebController(AgentGateway agentGateway) {
        return new QuickAiWebController(agentGateway);
    }

    @Bean
    @ConditionalOnBean(AgentGateway.class)
    @ConditionalOnMissingBean
    public QuickAiSseController quickAiSseController(AgentGateway agentGateway,
                                                     Executor quickAiWebSseExecutor,
                                                     QuickAiWebProperties properties,
                                                     CompositeAgentObserver agentObserver) {
        return new QuickAiSseController(agentGateway, quickAiWebSseExecutor, properties, agentObserver);
    }

    @Bean
    @ConditionalOnBean(AgentEvaluationService.class)
    @ConditionalOnMissingBean
    public QuickAiEvaluationController quickAiEvaluationController(AgentEvaluationService evaluationService) {
        return new QuickAiEvaluationController(evaluationService);
    }

}
