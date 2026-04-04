package org.dw.ai.core.runtime;

import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证工具循环达到上限时会显式失败，而不是静默返回空结果。
 */
class AgentToolLoopServiceTest {

    @Test
    void shouldFailWhenToolLoopExceedsMaxIterations() {
        ModelGateway modelGateway = mock(ModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);

        AgentToolCallRequest toolCall = new AgentToolCallRequest("tc-1", "echoTool", "{}");
        when(modelGateway.chat(any())).thenReturn(new AgentModelChatResponse("", List.of(toolCall), null, null));
        when(registry.descriptors()).thenReturn(List.of(new AgentToolDescriptor(
                "echoTool",
                "测试工具",
                "{}",
                false,
                "test",
                AgentToolRiskLevel.LOW,
                0,
                false,
                AgentToolApprovalMode.NONE)));
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-1", "echoTool", "{\"ok\":true}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.setRunId("run-1");
        state.setWorkflowId("wf-1");
        state.setOwnerId("u1");
        state.setSessionId("s1");
        state.setCurrentNodeId("agentToolLoopCmp");

        assertThatThrownBy(() -> service.execute(state))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("工具循环达到最大迭代次数");
    }

}
