package org.dw.ai.autoconfigure;

import java.util.List;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.autoconfigure.approval.ConsoleApprovalNotificationSender;
import org.dw.ai.autoconfigure.approval.QuickAiApprovalController;
import org.dw.ai.autoconfigure.approval.WebhookApprovalNotificationSender;
import org.dw.ai.core.approval.DefaultApprovalGateway;
import org.dw.ai.core.memory.AgentMemoryPolicyRegistry;
import org.dw.ai.core.memory.NoopAgentMemoryStore;
import org.dw.ai.core.observer.CompositeAgentObserver;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.runtime.AgentToolLoopService;
import org.dw.ai.core.store.InMemoryCheckpointStore;
import org.dw.ai.core.store.InMemoryRunStore;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.DirectToolInvocationHandler;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.DispatcherServlet;
import jakarta.validation.Validator;
import quick.start.boot.json.api.JsonOperations;

/**
 * AI 骨架基础自动装配。
 */
@AutoConfiguration(afterName = {
        "org.dw.ai.model.openai.autoconfigure.QuickAiOpenAiModelAutoConfiguration",
        "org.dw.ai.model.ollama.autoconfigure.QuickAiOllamaModelAutoConfiguration",
        "org.dw.ai.model.zhipu.autoconfigure.QuickAiZhipuModelAutoConfiguration",
        "org.dw.ai.memory.pgvector.autoconfigure.QuickAiPgvectorMemoryAutoConfiguration"
})
@EnableConfigurationProperties(QuickAiProperties.class)
public class QuickAiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AgentExecutionOptions agentExecutionOptions(QuickAiProperties properties) {
        return new AgentExecutionOptions(properties.getExecution().getMaxToolIterations(),
                properties.getExecution().getMemoryTopK());
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentMemoryPolicyRegistry agentMemoryPolicyRegistry(ObjectProvider<AgentMemoryPolicyProvider> providers) {
        return new AgentMemoryPolicyRegistry(providers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentToolRegistry agentToolRegistry(ApplicationContext applicationContext,
                                               JsonOperations jsonOperations,
                                               ObjectProvider<Validator> validatorProvider) {
        return new AgentToolRegistry(applicationContext, jsonOperations, validatorProvider.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean(CheckpointStore.class)
    public CheckpointStore checkpointStore() {
        return new InMemoryCheckpointStore();
    }

    @Bean
    @ConditionalOnMissingBean(RunStore.class)
    public RunStore runStore() {
        return new InMemoryRunStore();
    }

    @Bean
    @ConditionalOnMissingBean(AgentMemoryStore.class)
    public AgentMemoryStore agentMemoryStore() {
        return new NoopAgentMemoryStore();
    }

    @Bean
    @ConditionalOnMissingBean(ApprovalGateway.class)
    public ApprovalGateway approvalGateway(ObjectProvider<ApprovalNotificationSender> notificationSenders,
                                           ThreadPoolTaskExecutor quickAiApprovalNotificationExecutor) {
        return new DefaultApprovalGateway(notificationSenders.orderedStream().toList(), quickAiApprovalNotificationExecutor);
    }

    @Bean
    @ConditionalOnMissingBean(name = "quickAiApprovalNotificationExecutor")
    public ThreadPoolTaskExecutor quickAiApprovalNotificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("quick-ai-approval-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    @Bean
    @ConditionalOnProperty(prefix = "quick.ai.approval.notification", name = "console-enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "consoleApprovalNotificationSender")
    public ApprovalNotificationSender consoleApprovalNotificationSender(QuickAiProperties properties) {
        String baseUrl = properties.getApproval().getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return new ConsoleApprovalNotificationSender(null, null);
        }
        String normalizedBaseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String basePath = properties.getApproval().getWeb().getBasePath();
        return new ConsoleApprovalNotificationSender(
                normalizedBaseUrl + basePath + "/{runId}/approve",
                normalizedBaseUrl + basePath + "/{runId}/reject");
    }

    @Bean
    @ConditionalOnProperty(prefix = "quick.ai.approval.notification", name = "webhook-url")
    @ConditionalOnMissingBean(name = "webhookApprovalNotificationSender")
    public ApprovalNotificationSender webhookApprovalNotificationSender(QuickAiProperties properties,
                                                                       ObjectProvider<RestClient.Builder> restClientBuilderProvider) {
        RestClient.Builder builder = restClientBuilderProvider.getIfAvailable(RestClient::builder);
        return new WebhookApprovalNotificationSender(
                builder,
                properties.getApproval().getNotification().getWebhookUrl(),
                properties.getApproval().getNotification().getConnectTimeoutMillis(),
                properties.getApproval().getNotification().getReadTimeoutMillis());
    }

    @Bean
    @ConditionalOnMissingBean(AgentObserver.class)
    public AgentObserver agentObserver(ObjectProvider<AgentEventListener> listeners) {
        return new CompositeAgentObserver(listeners.orderedStream().distinct().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public ToolInvocationHandler toolInvocationHandler() {
        return new DirectToolInvocationHandler();
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentRuntimeService agentRuntimeService(RunStore runStore,
                                                   CheckpointStore checkpointStore,
                                                   AgentObserver agentObserver,
                                                   JsonOperations jsonOperations) {
        return new AgentRuntimeService(runStore, checkpointStore, agentObserver, jsonOperations);
    }

    @Bean
    @ConditionalOnBean(ModelGateway.class)
    @ConditionalOnMissingBean
    public AgentToolLoopService agentToolLoopService(ModelGateway modelGateway,
                                                     AgentToolRegistry agentToolRegistry,
                                                     AgentObserver agentObserver,
                                                     AgentExecutionOptions agentExecutionOptions,
                                                     AgentRuntimeService agentRuntimeService,
                                                     ToolInvocationHandler toolInvocationHandler) {
        return new AgentToolLoopService(modelGateway, agentToolRegistry, agentObserver, agentExecutionOptions,
                agentRuntimeService, toolInvocationHandler);
    }

    @Bean
    @ConditionalOnBean(AgentGateway.class)
    @ConditionalOnClass(DispatcherServlet.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "quick.ai.approval.web", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public QuickAiApprovalController quickAiApprovalController(AgentGateway agentGateway) {
        return new QuickAiApprovalController(agentGateway);
    }

}
