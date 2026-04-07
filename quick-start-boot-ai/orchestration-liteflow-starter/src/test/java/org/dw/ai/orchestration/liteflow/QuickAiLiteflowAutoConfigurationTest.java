package org.dw.ai.orchestration.liteflow;

import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.autoconfigure.QuickAiAutoConfiguration;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.runtime.AgentToolLoopService;
import org.dw.ai.orchestration.liteflow.autoconfigure.QuickAiLiteflowAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.json.api.JsonOperations;

import com.yomahub.liteflow.core.FlowExecutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * LiteFlow 默认组件自动装配测试。
 */
class QuickAiLiteflowAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiAutoConfiguration.class, QuickAiLiteflowAutoConfiguration.class))
            .withBean(FlowExecutor.class, () -> mock(FlowExecutor.class))
            .withBean(AgentRuntimeService.class, () -> mock(AgentRuntimeService.class))
            .withBean(JsonOperations.class, () -> mock(JsonOperations.class));

    @Test
    void shouldNotCreateModelDependentComponentsWhenModelRuntimeMissing() {
        this.contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean("agentToolLoopCmp");
            assertThat(context).doesNotHaveBean("agentMemoryWriteCmp");
            assertThat(context).hasBean("agentPromptCmp");
            assertThat(context).hasBean("agentMemoryReadCmp");
            assertThat(context).hasBean("agentApprovalCmp");
            assertThat(context).hasBean("agentFinalizeCmp");
        });
    }

    @Test
    void shouldCreateModelDependentComponentsWhenModelRuntimeReady() {
        this.contextRunner
                .withBean(ModelGateway.class, () -> mock(ModelGateway.class))
                .withBean(AgentToolLoopService.class, () -> mock(AgentToolLoopService.class))
                .run(context -> {
                    assertThat(context).hasBean("agentToolLoopCmp");
                    assertThat(context).hasBean("agentMemoryWriteCmp");
                });
    }

}
