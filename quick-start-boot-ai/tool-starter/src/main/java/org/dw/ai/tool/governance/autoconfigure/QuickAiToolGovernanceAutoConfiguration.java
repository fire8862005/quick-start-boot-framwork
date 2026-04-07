package org.dw.ai.tool.governance.autoconfigure;

import java.util.concurrent.Executor;

import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.dw.ai.tool.governance.GovernedToolInvocationHandler;
import org.dw.ai.tool.governance.InMemoryToolIdempotencyStore;
import org.dw.ai.tool.governance.ToolIdempotencyStore;
import org.dw.ai.tool.governance.config.QuickAiToolGovernanceProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 工具治理自动装配。
 */
@AutoConfiguration(beforeName = "org.dw.ai.autoconfigure.QuickAiAutoConfiguration")
@EnableConfigurationProperties(QuickAiToolGovernanceProperties.class)
public class QuickAiToolGovernanceAutoConfiguration {

    @Bean(name = "quickAiToolGovernanceExecutor")
    @ConditionalOnMissingBean(name = "quickAiToolGovernanceExecutor")
    public Executor quickAiToolGovernanceExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("quick-ai-tool-");
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    @Bean
    @ConditionalOnMissingBean
    public ToolIdempotencyStore toolIdempotencyStore(QuickAiToolGovernanceProperties properties) {
        return new InMemoryToolIdempotencyStore(properties.getIdempotency().getMaxEntries());
    }

    @Bean
    @ConditionalOnMissingBean(ToolInvocationHandler.class)
    public ToolInvocationHandler toolInvocationHandler(Executor quickAiToolGovernanceExecutor,
                                                       ToolIdempotencyStore toolIdempotencyStore,
                                                       QuickAiToolGovernanceProperties properties,
                                                       ApprovalGateway approvalGateway) {
        return new GovernedToolInvocationHandler(quickAiToolGovernanceExecutor, toolIdempotencyStore, properties, approvalGateway);
    }

}
