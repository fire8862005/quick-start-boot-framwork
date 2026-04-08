package org.dw.ai.web.autoconfigure;

import java.util.concurrent.Executor;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.config.QuickAiWebAuthMode;
import org.dw.ai.web.controller.QuickAiEvaluationController;
import org.dw.ai.web.controller.QuickAiSseController;
import org.dw.ai.web.controller.QuickAiWebController;
import org.dw.ai.web.service.EvaluationWebRequestAuthorizer;
import org.dw.ai.web.service.NoopEvaluationWebRequestAuthorizer;
import org.dw.ai.web.service.QuickAiEvaluationQueryService;
import org.dw.ai.web.service.QuickAiSseService;
import org.dw.ai.web.service.TokenEvaluationWebRequestAuthorizer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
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
    @ConditionalOnSingleCandidate(AgentStreamSubscriptionRegistry.class)
    @ConditionalOnMissingBean(QuickAiSseService.class)
    public QuickAiSseService quickAiSseService(AgentGateway agentGateway,
                                               Executor quickAiWebSseExecutor,
                                               QuickAiWebProperties properties,
                                               AgentStreamSubscriptionRegistry subscriptionRegistry) {
        return new QuickAiSseService(agentGateway, quickAiWebSseExecutor, properties, subscriptionRegistry);
    }

    @Bean
    @ConditionalOnBean(QuickAiSseService.class)
    @ConditionalOnMissingBean
    public QuickAiSseController quickAiSseController(QuickAiSseService quickAiSseService) {
        return new QuickAiSseController(quickAiSseService);
    }

    @Bean
    @ConditionalOnBean(AgentEvaluationService.class)
    @ConditionalOnProperty(prefix = "quick.ai.web.evaluation", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public EvaluationWebRequestAuthorizer evaluationWebRequestAuthorizer(QuickAiWebProperties properties) {
        QuickAiWebProperties.Evaluation evaluation = properties.getEvaluation();
        if (evaluation.getAuthMode() == QuickAiWebAuthMode.NONE) {
            return new NoopEvaluationWebRequestAuthorizer();
        }
        if (evaluation.getAuthToken() == null || evaluation.getAuthToken().isBlank()) {
            throw new IllegalStateException("quick.ai.web.evaluation.auth-token 未配置，evaluation 调试接口默认要求开启 token 鉴权");
        }
        return new TokenEvaluationWebRequestAuthorizer(evaluation.getAuthHeaderName(), evaluation.getAuthToken());
    }

    @Bean
    @ConditionalOnBean({AgentEvaluationService.class, EvaluationWebRequestAuthorizer.class})
    @ConditionalOnProperty(prefix = "quick.ai.web.evaluation", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public QuickAiEvaluationQueryService quickAiEvaluationQueryService(AgentEvaluationService evaluationService,
                                                                       EvaluationWebRequestAuthorizer authorizer) {
        return new QuickAiEvaluationQueryService(evaluationService, authorizer);
    }

    @Bean
    @ConditionalOnBean(QuickAiEvaluationQueryService.class)
    @ConditionalOnMissingBean
    public QuickAiEvaluationController quickAiEvaluationController(QuickAiEvaluationQueryService evaluationQueryService) {
        return new QuickAiEvaluationController(evaluationQueryService);
    }

}
