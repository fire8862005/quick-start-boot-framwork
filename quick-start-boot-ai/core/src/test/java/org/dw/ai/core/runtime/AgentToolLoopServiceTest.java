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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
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
                AgentToolApprovalMode.NONE,
                null)));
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

    @Test
    void shouldReturnDirectWhenToolDescriptorMarksReturnDirect() {
        ModelGateway modelGateway = mock(ModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);

        AgentToolCallRequest toolCall = new AgentToolCallRequest("tc-2", "directTool", "{}");
        AgentToolDescriptor directDescriptor = new AgentToolDescriptor(
                "directTool",
                "直接返回工具",
                "{}",
                true,
                "test",
                AgentToolRiskLevel.LOW,
                0,
                false,
                AgentToolApprovalMode.NONE,
                null);
        when(modelGateway.chat(any())).thenReturn(new AgentModelChatResponse("", List.of(toolCall), null, null));
        when(registry.descriptors()).thenReturn(List.of(directDescriptor));
        when(registry.getDescriptor("directTool")).thenReturn(directDescriptor);
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-2", "directTool", "{\"value\":\"ok\"}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                registry,
                observer,
                new AgentExecutionOptions(2, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.setRunId("run-2");
        state.setWorkflowId("wf-2");
        state.setOwnerId("u2");
        state.setSessionId("s2");
        state.setCurrentNodeId("agentToolLoopCmp");

        service.execute(state);

        assertThat(state.getOutputText()).isEqualTo("{\"value\":\"ok\"}");
        assertThat(state.getToolLoopIteration()).isZero();
    }

    @Test
    void shouldResumeFromPendingToolCallsBeforeInvokingModelAgain() {
        ModelGateway modelGateway = mock(ModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);

        AgentToolCallRequest toolCall = new AgentToolCallRequest("tc-3", "echoTool", "{}");
        when(modelGateway.chat(any())).thenReturn(new AgentModelChatResponse("tool resumed", List.of(), null, null));
        when(registry.descriptors()).thenReturn(List.of());
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-3", "echoTool", "{\"ok\":true}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                registry,
                observer,
                new AgentExecutionOptions(2, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.setRunId("run-3");
        state.setWorkflowId("wf-3");
        state.setOwnerId("u3");
        state.setSessionId("s3");
        state.setCurrentNodeId("agentToolLoopCmp");
        state.setToolLoopIteration(1);
        state.replacePendingToolCalls(List.of(toolCall));

        service.execute(state);

        org.mockito.InOrder inOrder = inOrder(toolInvocationHandler, modelGateway);
        inOrder.verify(toolInvocationHandler).execute(any(), any(), any(), any());
        inOrder.verify(modelGateway).chat(any());
        assertThat(state.getOutputText()).isEqualTo("tool resumed");
    }

}
