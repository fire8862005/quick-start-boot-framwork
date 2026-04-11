package org.dw.ai.orchestration.liteflow.autoconfigure;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.runtime.AgentToolLoopService;
import org.dw.ai.orchestration.liteflow.cmp.AgentApprovalComponent;
import org.dw.ai.orchestration.liteflow.cmp.AgentFinalizeComponent;
import org.dw.ai.orchestration.liteflow.cmp.AgentMemoryReadComponent;
import org.dw.ai.orchestration.liteflow.cmp.AgentMemoryWriteComponent;
import org.dw.ai.orchestration.liteflow.cmp.AgentPromptComponent;
import org.dw.ai.orchestration.liteflow.cmp.AgentToolLoopComponent;
import org.dw.ai.orchestration.liteflow.gateway.LiteflowAgentGateway;
import org.dw.ai.orchestration.liteflow.runtime.LiteflowChildAgentExecutor;
import org.dw.ai.orchestration.liteflow.runtime.WaitingChildParentStateLoader;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.springboot.LiteflowProperty;

import quick.start.boot.json.api.JsonOperations;

/**
 * LiteFlow 编排自动装配。
 */
@AutoConfiguration
@ConditionalOnBean(FlowExecutor.class)
public class QuickAiLiteflowAutoConfiguration {

    @Bean
    public static BeanPostProcessor liteflowPropertyDefaultRuleSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof LiteflowProperty property) {
                    if (property.getRuleSource() == null || property.getRuleSource().isBlank()
                            || "config/flow.xml".equals(property.getRuleSource())) {
                        property.setRuleSource("classpath:liteflow/flow.el.xml");
                    }
                }
                return bean;
            }
        };
    }

    @Bean("agentPromptCmp")
    @ConditionalOnMissingBean(name = "agentPromptCmp")
    public AgentPromptComponent agentPromptComponent() {
        return new AgentPromptComponent();
    }

    @Bean("agentMemoryReadCmp")
    @ConditionalOnMissingBean(name = "agentMemoryReadCmp")
    public AgentMemoryReadComponent agentMemoryReadComponent() {
        return new AgentMemoryReadComponent();
    }

    @Bean("agentToolLoopCmp")
    @ConditionalOnBean(AgentToolLoopService.class)
    @ConditionalOnMissingBean(name = "agentToolLoopCmp")
    public AgentToolLoopComponent agentToolLoopComponent() {
        return new AgentToolLoopComponent();
    }

    @Bean("agentApprovalCmp")
    @ConditionalOnMissingBean(name = "agentApprovalCmp")
    public AgentApprovalComponent agentApprovalComponent() {
        return new AgentApprovalComponent();
    }

    @Bean("agentMemoryWriteCmp")
    @ConditionalOnBean(ModelGateway.class)
    @ConditionalOnMissingBean(name = "agentMemoryWriteCmp")
    public AgentMemoryWriteComponent agentMemoryWriteComponent() {
        return new AgentMemoryWriteComponent();
    }

    @Bean("agentFinalizeCmp")
    @ConditionalOnMissingBean(name = "agentFinalizeCmp")
    public AgentFinalizeComponent agentFinalizeComponent() {
        return new AgentFinalizeComponent();
    }

    @Bean
    @ConditionalOnMissingBean(ChildAgentExecutor.class)
    public ChildAgentExecutor childAgentExecutor(FlowExecutor flowExecutor,
                                                 AgentRuntimeService agentRuntimeService,
                                                 AgentStreamPublisher agentStreamPublisher) {
        return new LiteflowChildAgentExecutor(flowExecutor, agentRuntimeService, agentStreamPublisher);
    }

    @Bean
    @ConditionalOnMissingBean(AgentGateway.class)
    public AgentGateway agentGateway(FlowExecutor flowExecutor,
                                     AgentRuntimeService agentRuntimeService,
                                     WaitingChildParentStateLoader waitingChildParentStateLoader,
                                     AgentStreamPublisher agentStreamPublisher) {
        return new LiteflowAgentGateway(flowExecutor, agentRuntimeService, waitingChildParentStateLoader,
                agentStreamPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public WaitingChildParentStateLoader waitingChildParentStateLoader(RunStore runStore,
                                                                       CheckpointStore checkpointStore,
                                                                       JsonOperations jsonOperations) {
        return new WaitingChildParentStateLoader(runStore, checkpointStore, jsonOperations);
    }

}
