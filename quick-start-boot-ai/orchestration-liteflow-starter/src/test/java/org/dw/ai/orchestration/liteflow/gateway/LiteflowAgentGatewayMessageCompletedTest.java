package org.dw.ai.orchestration.liteflow.gateway;

import java.util.Map;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 MESSAGE_COMPLETED 的发布时机必须以“整次 LiteFlow 运行成功完成”为准。
 */
class LiteflowAgentGatewayMessageCompletedTest {

    @Test
    void shouldPublishMessageCompletedAfterRuntimeCompleteAndAfterFinalResponseReady() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.moveToNode("agentFinalizeCmp");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-main");
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "agent-parent");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent-root");

        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        when(runtimeService.initializeState(any())).thenReturn(state);
        when(liteflowResponse.isSuccess()).thenReturn(true);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(context);
        when(flowExecutor.execute2Resp(eq("wf-1"), same(state), eq(AgentFlowContext.class))).thenReturn(liteflowResponse);

        AgentResponse finalResponse = new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.COMPLETED,
                "agentFinalizeCmp",
                "ok",
                null,
                null,
                null);
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);
        AgentResponse returned = gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello",
                Map.of(AgentRequestMetadataKeys.AGENT_ID, "agent-main")));

        assertThat(returned).isSameAs(finalResponse);

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        AgentStreamEvent published = eventCaptor.getValue();
        assertThat(published.eventType()).isEqualTo(AgentStreamEventType.MESSAGE_COMPLETED);
        assertThat(published.payloadType()).isEqualTo(AgentStreamPayloadType.MESSAGE);
        assertThat(published.payload()).isSameAs(finalResponse);
        assertThat(published.agentId()).isEqualTo("agent-main");
        assertThat(published.parentAgentId()).isEqualTo("agent-parent");
        assertThat(published.rootAgentId()).isEqualTo("agent-root");

        InOrder inOrder = inOrder(runtimeService, publisher);
        inOrder.verify(runtimeService).complete(state);
        inOrder.verify(runtimeService).toResponse("run-1");
        inOrder.verify(publisher).publish(any());
    }

    @Test
    void shouldFallbackIdentityWhenExplicitAgentIdMissing() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.moveToNode("agentFinalizeCmp");
        // 不写入 AGENT_ID/PARENT_AGENT_ID/ROOT_AGENT_ID，验证网关层兜底规则

        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        when(runtimeService.initializeState(any())).thenReturn(state);
        when(liteflowResponse.isSuccess()).thenReturn(true);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(context);
        when(flowExecutor.execute2Resp(eq("wf-1"), same(state), eq(AgentFlowContext.class))).thenReturn(liteflowResponse);

        AgentResponse finalResponse = new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.COMPLETED,
                "agentFinalizeCmp",
                "ok",
                null,
                null,
                null);
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);
        gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello"));

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        AgentStreamEvent published = eventCaptor.getValue();
        assertThat(published.agentId()).isEqualTo("agent:run-1:root");
        assertThat(published.parentAgentId()).isNull();
        assertThat(published.rootAgentId()).isEqualTo("agent:run-1:root");
    }

    @Test
    void shouldNotWipeExplicitParentAndRootWhenAgentIdMissing() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.moveToNode("agentFinalizeCmp");
        // 不写入 AGENT_ID，但显式写入 parent/root，验证兜底 agentId 时不会擦除显式字段
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "parent-1");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "root-1");

        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        when(runtimeService.initializeState(any())).thenReturn(state);
        when(liteflowResponse.isSuccess()).thenReturn(true);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(context);
        when(flowExecutor.execute2Resp(eq("wf-1"), same(state), eq(AgentFlowContext.class))).thenReturn(liteflowResponse);

        AgentResponse finalResponse = new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.COMPLETED,
                "agentFinalizeCmp",
                "ok",
                null,
                null,
                null);
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);
        gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello"));

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        AgentStreamEvent published = eventCaptor.getValue();
        assertThat(published.agentId()).isEqualTo("agent:run-1:root");
        assertThat(published.parentAgentId()).isEqualTo("parent-1");
        assertThat(published.rootAgentId()).isEqualTo("root-1");
    }

    @Test
    void shouldFallbackRootAgentIdToAgentIdWhenOnlyAgentIdExplicitPresent() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.moveToNode("agentFinalizeCmp");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-main");
        // 只设置 AGENT_ID，不写入 parent/root，验证发布侧兜底：parent=null, root=agentId

        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        when(runtimeService.initializeState(any())).thenReturn(state);
        when(liteflowResponse.isSuccess()).thenReturn(true);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(context);
        when(flowExecutor.execute2Resp(eq("wf-1"), same(state), eq(AgentFlowContext.class))).thenReturn(liteflowResponse);

        AgentResponse finalResponse = new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.COMPLETED,
                "agentFinalizeCmp",
                "ok",
                null,
                null,
                null);
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);
        gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello",
                Map.of(AgentRequestMetadataKeys.AGENT_ID, "agent-main")));

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher).publish(eventCaptor.capture());
        AgentStreamEvent published = eventCaptor.getValue();
        assertThat(published.agentId()).isEqualTo("agent-main");
        assertThat(published.parentAgentId()).isNull();
        assertThat(published.rootAgentId()).isEqualTo("agent-main");
    }

    @Test
    void shouldNotPublishMessageCompletedWhenLiteflowFails() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.moveToNode("agentToolLoopCmp");

        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        when(runtimeService.initializeState(any())).thenReturn(state);
        when(liteflowResponse.isSuccess()).thenReturn(false);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(context);
        when(liteflowResponse.getCause()).thenReturn(new IllegalStateException("boom"));
        when(flowExecutor.execute2Resp(eq("wf-1"), same(state), eq(AgentFlowContext.class))).thenReturn(liteflowResponse);

        when(runtimeService.toResponse("run-1")).thenReturn(new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.FAILED,
                "agentToolLoopCmp",
                null,
                "boom",
                null,
                null));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, publisher);
        gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello"));

        verify(runtimeService).fail(state, "boom");
        verify(publisher, never()).publish(any());
    }
}
