package org.dw.ai.autoconfigure;

import java.util.List;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.api.port.AgentEventSubscriptionRegistry;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.autoconfigure.approval.ConsoleApprovalNotificationSender;
import org.dw.ai.autoconfigure.approval.NoopApprovalWebRequestAuthorizer;
import org.dw.ai.autoconfigure.approval.ApprovalWebAuthMode;
import org.dw.ai.autoconfigure.approval.ApprovalWebRequestAuthorizer;
import org.dw.ai.autoconfigure.approval.QuickAiApprovalController;
import org.dw.ai.autoconfigure.approval.QuickAiApprovalService;
import org.dw.ai.autoconfigure.approval.TokenApprovalWebRequestAuthorizer;
import org.dw.ai.autoconfigure.approval.WebhookApprovalNotificationSender;
import org.dw.ai.autoconfigure.tool.SpringAgentToolCandidateResolver;
import org.dw.ai.core.approval.DefaultApprovalGateway;
import org.dw.ai.core.memory.AgentMemoryPolicyRegistry;
import org.dw.ai.core.memory.NoopAgentMemoryStore;
import org.dw.ai.core.observer.CompositeAgentObserver;
import org.dw.ai.core.observer.NoopAgentObserver;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.runtime.AgentToolLoopService;
import org.dw.ai.core.runtime.stream.AssistantMessageAccumulator;
import org.dw.ai.core.runtime.stream.ToolCallAccumulator;
import org.dw.ai.core.runtime.stream.ToolLoopStreamStateMachine;
import org.dw.ai.core.stream.InMemoryAgentStreamBus;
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
        "org.dw.ai.tool.governance.autoconfigure.QuickAiToolGovernanceAutoConfiguration",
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
    public SpringAgentToolCandidateResolver springAgentToolCandidateResolver() {
        return new SpringAgentToolCandidateResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentToolRegistry agentToolRegistry(ApplicationContext applicationContext,
                                               SpringAgentToolCandidateResolver candidateResolver,
                                               JsonOperations jsonOperations,
                                               ObjectProvider<Validator> validatorProvider) {
        return AgentToolRegistry.fromCandidates(candidateResolver.resolve(applicationContext), jsonOperations,
                validatorProvider.getIfAvailable());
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

    @Bean(name = "quickAiCompositeAgentObserver")
    @ConditionalOnMissingBean(AgentObserver.class)
    public CompositeAgentObserver compositeAgentObserver(ObjectProvider<AgentEventListener> listeners) {
        return new CompositeAgentObserver(listeners.orderedStream().distinct().toList());
    }

    @Bean
    @ConditionalOnMissingBean(AgentEventSubscriptionRegistry.class)
    public AgentEventSubscriptionRegistry agentEventSubscriptionRegistry(
            ObjectProvider<CompositeAgentObserver> compositeObserverProvider) {
        CompositeAgentObserver compositeObserver = compositeObserverProvider.getIfAvailable();
        if (compositeObserver != null) {
            return compositeObserver;
        }
        // 没有动态订阅能力时返回空实现，避免非 SSE 场景因缺少该端口而启动失败。
        return (filter, listener) -> () -> {
        };
    }

    @Bean
    @ConditionalOnMissingBean(AgentObserver.class)
    public AgentObserver agentObserver(ObjectProvider<CompositeAgentObserver> compositeObserverProvider) {
        CompositeAgentObserver compositeObserver = compositeObserverProvider.getIfAvailable();
        if (compositeObserver != null) {
            return compositeObserver;
        }
        return new NoopAgentObserver();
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

    /**
     * 注册内存事件总线，供上下文共享发布与订阅能力。
     */
    @Bean
    @ConditionalOnMissingBean(InMemoryAgentStreamBus.class)
    public InMemoryAgentStreamBus inMemoryAgentStreamBus() {
        return new InMemoryAgentStreamBus();
    }

    /**
     * 让事件总线同时作为发布者 Bean，避免多实例竞态。
     */
    @Bean
    @ConditionalOnMissingBean(AgentStreamPublisher.class)
    public AgentStreamPublisher agentStreamPublisher(InMemoryAgentStreamBus bus) {
        return bus;
    }

    /**
     * 暴露用于注册上下文事件监听器的注册表实现。
     */
    @Bean
    @ConditionalOnMissingBean(AgentStreamSubscriptionRegistry.class)
    public AgentStreamSubscriptionRegistry agentStreamSubscriptionRegistry(InMemoryAgentStreamBus bus) {
        return bus;
    }

    /**
     * 提供助手消息文本聚合器，供后续状态机复用。
     */
    @Bean
    @ConditionalOnMissingBean
    public AssistantMessageAccumulator assistantMessageAccumulator() {
        return new AssistantMessageAccumulator();
    }

    /**
     * 提供工具调用聚合器，用于记录完成的工具交互。
     */
    @Bean
    @ConditionalOnMissingBean
    public ToolCallAccumulator toolCallAccumulator() {
        return new ToolCallAccumulator();
    }

    /**
     * 负责消费模型事件并驱动两个累加器的状态机。
     */
    @Bean
    @ConditionalOnMissingBean
    public ToolLoopStreamStateMachine toolLoopStreamStateMachine(AssistantMessageAccumulator assistantMessageAccumulator,
                                                                 ToolCallAccumulator toolCallAccumulator) {
        return new ToolLoopStreamStateMachine(assistantMessageAccumulator, toolCallAccumulator);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(DispatcherServlet.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "quick.ai.approval.web", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ApprovalWebRequestAuthorizer approvalWebRequestAuthorizer(QuickAiProperties properties) {
        QuickAiProperties.Approval.Web web = properties.getApproval().getWeb();
        if (web.getAuthMode() == ApprovalWebAuthMode.NONE) {
            return new NoopApprovalWebRequestAuthorizer();
        }
        if (web.getAuthToken() == null || web.getAuthToken().isBlank()) {
            throw new IllegalStateException("quick.ai.approval.web.auth-token 未配置，审批接口默认要求开启 token 鉴权");
        }
        return new TokenApprovalWebRequestAuthorizer(web.getAuthHeaderName(), web.getAuthToken());
    }

    @Bean
    @ConditionalOnBean(AgentGateway.class)
    @ConditionalOnClass(DispatcherServlet.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "quick.ai.approval.web", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public QuickAiApprovalService quickAiApprovalService(AgentGateway agentGateway,
                                                         ApprovalGateway approvalGateway,
                                                         ApprovalWebRequestAuthorizer approvalWebRequestAuthorizer) {
        return new QuickAiApprovalService(agentGateway, approvalGateway, approvalWebRequestAuthorizer);
    }

    @Bean
    @ConditionalOnBean(AgentGateway.class)
    @ConditionalOnClass(DispatcherServlet.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "quick.ai.approval.web", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public QuickAiApprovalController quickAiApprovalController(QuickAiApprovalService quickAiApprovalService) {
        return new QuickAiApprovalController(quickAiApprovalService);
    }

}
