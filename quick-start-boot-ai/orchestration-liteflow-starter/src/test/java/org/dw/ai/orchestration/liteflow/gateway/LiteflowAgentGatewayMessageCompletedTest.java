package org.dw.ai.orchestration.liteflow.gateway;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.runtime.WaitingChildParentStateLoader;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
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
                List.of());
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);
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
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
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
                List.of());
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);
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
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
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
                List.of());
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);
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
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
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
                List.of());
        when(runtimeService.toResponse("run-1")).thenReturn(finalResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);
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
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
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
                List.of()));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);
        gateway.start(new AgentRequest("wf-1", "u1", "s1", "hello"));

        verify(runtimeService).fail(state, "boom");
        verify(publisher, never()).publish(any());
    }

    @Test
    void shouldContinueWaitingParentAfterApprovedChildResume() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentContinueCmp");
        parentState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-parent");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class))).thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(true);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                "child-resumed",
                null,
                null,
                List.of()));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                java.time.LocalDateTime.now())));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                "child-run-1"));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class))).thenReturn(parentResponse);
        when(parentResponse.isSuccess()).thenReturn(true);
        when(parentResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.COMPLETED,
                "parentContinueCmp",
                "parent-done",
                null,
                null,
                List.of()));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        AgentResponse returned = gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        assertThat(returned.runId()).isEqualTo("child-run-1");
        verify(waitingChildParentStateLoader).restore("parent-run-1", "child-run-1");
        verify(flowExecutor).execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class));
    }

    @Test
    void shouldStopCascadeWhenParentContinuationReentersWaitingApproval() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childLiteflowResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentLiteflowResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentApprovalCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childLiteflowResponse);
        when(childLiteflowResponse.isSuccess()).thenReturn(true);
        when(childLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                "child-resumed",
                null,
                null,
                List.of()));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                java.time.LocalDateTime.now())));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                "child-run-1"));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentLiteflowResponse);
        when(parentLiteflowResponse.isSuccess()).thenReturn(false);
        when(parentLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(parentLiteflowResponse.getCause()).thenReturn(new org.dw.ai.orchestration.liteflow.AgentInterruptException(
                org.dw.ai.api.model.InterruptType.APPROVAL,
                "parent approval required",
                new org.dw.ai.api.model.ApprovalRequest(
                        "approval-1",
                        "parent-run-1",
                        "parent-main",
                        "审批",
                        "请审批",
                        java.time.LocalDateTime.now(),
                        java.util.Map.of())));
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.WAITING_APPROVAL,
                "parentApprovalCmp",
                null,
                null,
                null,
                List.of()));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        AgentResponse returned = gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        assertThat(returned.runId()).isEqualTo("child-run-1");
        verify(runtimeService).interrupt(parentState, org.dw.ai.api.model.InterruptType.APPROVAL, "parent approval required");
        verify(runtimeService, never()).findRunRelation("parent-run-1");
    }

    @Test
    void shouldStopCascadeWhenParentContinuationReentersWaitingChild() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childLiteflowResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentLiteflowResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentDispatchChildCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childLiteflowResponse);
        when(childLiteflowResponse.isSuccess()).thenReturn(true);
        when(childLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                "child-resumed",
                null,
                null,
                List.of()));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                java.time.LocalDateTime.now())));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                "child-run-1"));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentLiteflowResponse);
        when(parentLiteflowResponse.isSuccess()).thenReturn(false);
        when(parentLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-2");
        when(parentLiteflowResponse.getCause()).thenReturn(new org.dw.ai.orchestration.liteflow.AgentInterruptException(
                org.dw.ai.api.model.InterruptType.MANUAL,
                "parent waiting child",
                null));
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                null,
                "child-run-2"));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        AgentResponse returned = gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        assertThat(returned.runId()).isEqualTo("child-run-1");
        verify(runtimeService).interrupt(parentState, org.dw.ai.api.model.InterruptType.MANUAL, "parent waiting child");
        verify(runtimeService, never()).findRunRelation("parent-run-1");
    }

    @Test
    void shouldStopCascadeWhenParentContinuationFails() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childLiteflowResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentLiteflowResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentFailCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childLiteflowResponse);
        when(childLiteflowResponse.isSuccess()).thenReturn(true);
        when(childLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                "child-resumed",
                null,
                null,
                List.of()));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                java.time.LocalDateTime.now())));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                "child-run-1"));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                null,
                null,
                java.time.LocalDateTime.now(),
                java.time.LocalDateTime.now(),
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentLiteflowResponse);
        when(parentLiteflowResponse.isSuccess()).thenReturn(false);
        when(parentLiteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(parentLiteflowResponse.getCause()).thenReturn(new IllegalStateException("parent failed"));
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.FAILED,
                "parentFailCmp",
                null,
                "parent failed",
                null,
                List.of()));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        AgentResponse returned = gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        assertThat(returned.runId()).isEqualTo("child-run-1");
        verify(runtimeService).fail(parentState, "parent failed");
    }

    @Test
    void shouldKeepParentWaitingUntilEveryParallelChildCompletes() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(true);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                "child-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relation1 = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        AgentRunRelationRecord relation2 = new AgentRunRelationRecord(
                "child-run-2",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child-2",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now.plusSeconds(1));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(relation1));
        when(runtimeService.findChildRunRelations("parent-run-1")).thenReturn(List.of(relation1, relation2));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1", "child-run-2")));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childResumeReplyCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-2")).thenReturn(new AgentRunView(
                "child-run-2",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childWaitingCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        verify(waitingChildParentStateLoader, never()).restore(any(), any());
        verify(flowExecutor, never()).execute2Resp(eq("parent-main"), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldCascadeParentContinuationOnlyAfterLastParallelChildCompletes() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-2", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childFinalCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child-2");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentContinueCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-2", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(true);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-2")).thenReturn(new AgentResponse(
                "child-run-2",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                "child-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relation1 = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        AgentRunRelationRecord relation2 = new AgentRunRelationRecord(
                "child-run-2",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child-2",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now.plusSeconds(1));

        when(runtimeService.findRunRelation("child-run-2")).thenReturn(Optional.of(relation2));
        when(runtimeService.findChildRunRelations("parent-run-1")).thenReturn(List.of(relation1, relation2));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1", "child-run-2")));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-2")).thenReturn(new AgentRunView(
                "child-run-2",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));

        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-2")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentResponse);
        when(parentResponse.isSuccess()).thenReturn(true);
        when(parentResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.COMPLETED,
                "parentContinueCmp",
                "parent-done",
                null,
                null,
                List.of()));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("child-run-2", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        verify(waitingChildParentStateLoader).restore("parent-run-1", "child-run-2");
        verify(flowExecutor).execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class));
    }

    @Test
    void shouldFailParentWhenParallelChildFails() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childResumeReplyCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentContinueCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(false);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(childResponse.getCause()).thenReturn(new IllegalStateException("child failure"));
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.FAILED,
                "childResumeReplyCmp",
                null,
                "child failure",
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relation1 = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        AgentRunRelationRecord relation2 = new AgentRunRelationRecord(
                "child-run-2",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child-2",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now.plusSeconds(1));

        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(relation1));
        when(runtimeService.findChildRunRelations("parent-run-1")).thenReturn(List.of(relation1, relation2));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1", "child-run-2")));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.FAILED,
                "childResumeReplyCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-2")).thenReturn(new AgentRunView(
                "child-run-2",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childWaitingCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));

        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        verify(runtimeService).fail(parentState, "child failure");
        verify(flowExecutor, never()).execute2Resp(eq("parent-main"), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldPropagateFailureFromGrandChildToRoot() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse grandchildResponse = mock(LiteflowResponse.class);

        AgentState grandchildState = new AgentState();
        grandchildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "hello");
        grandchildState.moveToNode("grandchildFailCmp");

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "child input");
        childState.moveToNode("childWaitCmp");

        AgentState rootState = new AgentState();
        rootState.bindRunContext("root-run-1", "root-workflow", "u1", "s1", "root input");
        rootState.moveToNode("rootWaitCmp");

        AgentFlowContext grandchildContext = new AgentFlowContext();
        grandchildContext.setState(grandchildState);

        when(runtimeService.restoreState("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(grandchildState);
        when(flowExecutor.execute2Resp(eq("grandchild-workflow"), same(grandchildState), eq(AgentFlowContext.class)))
                .thenReturn(grandchildResponse);
        when(grandchildResponse.isSuccess()).thenReturn(false);
        when(grandchildResponse.getContextBean(AgentFlowContext.class)).thenReturn(grandchildContext);
        when(grandchildResponse.getCause()).thenReturn(new IllegalStateException("grandchild failure"));
        when(runtimeService.toResponse("grandchild-run-1")).thenReturn(new AgentResponse(
                "grandchild-run-1",
                "grandchild-workflow",
                AgentRunStatus.FAILED,
                "grandchildFailCmp",
                null,
                "grandchild failure",
                null,
                List.of()));

        AgentRunRelationRecord grandchildToChild = new AgentRunRelationRecord(
                "grandchild-run-1",
                "child-run-1",
                "root-run-1",
                "agent-child",
                "agent-grandchild",
                "childDispatchCmp",
                "child-run",
                null,
                null,
                null,
                LocalDateTime.now());
        AgentRunRelationRecord childToRoot = new AgentRunRelationRecord(
                "child-run-1",
                "root-run-1",
                "root-run-1",
                "agent-root",
                "agent-child",
                "rootDispatchCmp",
                "child-run",
                null,
                null,
                null,
                LocalDateTime.now().plusSeconds(1));

        when(runtimeService.findRunRelation("grandchild-run-1")).thenReturn(Optional.of(grandchildToChild));
        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(childToRoot));
        when(runtimeService.findRunRelation("root-run-1")).thenReturn(Optional.empty());
        when(runtimeService.getRunView("grandchild-run-1")).thenReturn(new AgentRunView(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.FAILED,
                "grandchildFailCmp",
                null,
                "grandchild failure",
                LocalDateTime.now(),
                LocalDateTime.now(),
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childWaitCmp",
                null,
                null,
                LocalDateTime.now(),
                LocalDateTime.now(),
                null,
                List.of("grandchild-run-1")));
        when(runtimeService.getRunView("root-run-1")).thenReturn(new AgentRunView(
                "root-run-1",
                "root-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "rootWaitCmp",
                null,
                null,
                LocalDateTime.now(),
                LocalDateTime.now(),
                null,
                List.of("child-run-1")));

        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-workflow",
                AgentRunStatus.FAILED,
                "childWaitCmp",
                null,
                "grandchild failure",
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("child-run-1", "grandchild-run-1")).thenReturn(childState);
        when(waitingChildParentStateLoader.restore("root-run-1", "child-run-1")).thenReturn(rootState);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        InOrder inOrder = inOrder(waitingChildParentStateLoader, runtimeService);
        inOrder.verify(waitingChildParentStateLoader).restore("child-run-1", "grandchild-run-1");
        inOrder.verify(runtimeService).fail(childState, "grandchild failure");
        inOrder.verify(waitingChildParentStateLoader).restore("root-run-1", "child-run-1");
        inOrder.verify(runtimeService).fail(rootState, "grandchild failure");
        verify(flowExecutor, never()).execute2Resp(eq("child-workflow"), any(), eq(AgentFlowContext.class));
        verify(flowExecutor, never()).execute2Resp(eq("root-workflow"), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldCascadeFailureFromGrandchildToRoot() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);

        AgentState grandchildState = new AgentState();
        grandchildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "hello");
        grandchildState.moveToNode("grandchildFinalCmp");

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "hello");
        childState.moveToNode("childContinueCmp");

        AgentState rootState = new AgentState();
        rootState.bindRunContext("root-run-1", "root-workflow", "u1", "s1", "hello");
        rootState.moveToNode("rootContinueCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(grandchildState);

        when(runtimeService.restoreState("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(grandchildState);
        when(flowExecutor.execute2Resp(eq("grandchild-workflow"), same(grandchildState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(false);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(childResponse.getCause()).thenReturn(new IllegalStateException("grandchild failure"));
        when(runtimeService.toResponse("grandchild-run-1")).thenReturn(new AgentResponse(
                "grandchild-run-1",
                "grandchild-workflow",
                AgentRunStatus.FAILED,
                "grandchildResumeCmp",
                null,
                "grandchild failure",
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relationToChild = new AgentRunRelationRecord(
                "grandchild-run-1",
                "child-run-1",
                "child-run-1",
                "agent-child",
                "agent-grandchild",
                "childDispatchCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        AgentRunRelationRecord relationToRoot = new AgentRunRelationRecord(
                "child-run-1",
                "root-run-1",
                "root-run-1",
                "agent-root",
                "agent-child",
                "rootDispatchCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now.plusSeconds(1));

        when(runtimeService.findRunRelation("grandchild-run-1")).thenReturn(Optional.of(relationToChild));
        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(relationToRoot));
        when(runtimeService.findRunRelation("root-run-1")).thenReturn(Optional.empty());
        when(runtimeService.getRunView("grandchild-run-1")).thenReturn(new AgentRunView(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.FAILED,
                "grandchildResumeCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("grandchild-run-1")));
        when(runtimeService.getRunView("root-run-1")).thenReturn(new AgentRunView(
                "root-run-1",
                "root-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "rootDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1")));

        when(waitingChildParentStateLoader.restore("child-run-1", "grandchild-run-1")).thenReturn(childState);
        when(waitingChildParentStateLoader.restore("root-run-1", "child-run-1")).thenReturn(rootState);

        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-workflow",
                AgentRunStatus.FAILED,
                "childContinueCmp",
                null,
                "grandchild failure",
                null,
                List.of()));
        when(runtimeService.toResponse("root-run-1")).thenReturn(new AgentResponse(
                "root-run-1",
                "root-workflow",
                AgentRunStatus.FAILED,
                "rootContinueCmp",
                null,
                "grandchild failure",
                null,
                List.of()));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        InOrder inOrder = inOrder(runtimeService);
        inOrder.verify(runtimeService).fail(childState, "grandchild failure");
        inOrder.verify(runtimeService).toResponse("child-run-1");
        inOrder.verify(runtimeService).fail(rootState, "grandchild failure");
        inOrder.verify(runtimeService).toResponse("root-run-1");
        verify(waitingChildParentStateLoader).restore("child-run-1", "grandchild-run-1");
        verify(waitingChildParentStateLoader).restore("root-run-1", "child-run-1");
    }

    @Test
    void shouldCascadeParentContinuationAfterChildStartCompletesLastWaitingChild() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-2", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childFinalCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child-2");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentContinueCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.initializeState(any())).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(true);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-2")).thenReturn(new AgentResponse(
                "child-run-2",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                "child-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-2",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child-2",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        when(runtimeService.findRunRelation("child-run-2")).thenReturn(Optional.of(relation));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1", "child-run-2")));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("child-run-2")).thenReturn(new AgentRunView(
                "child-run-2",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-2")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentResponse);
        when(parentResponse.isSuccess()).thenReturn(true);
        when(parentResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.COMPLETED,
                "parentContinueCmp",
                "parent-done",
                null,
                null,
                List.of()));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        AgentResponse returned = gateway.start(new AgentRequest("child-worker", "u1", "s1", "hello"));

        assertThat(returned.runId()).isEqualTo("child-run-2");
        verify(waitingChildParentStateLoader).restore("parent-run-1", "child-run-2");
        verify(flowExecutor).execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class));
    }

    @Test
    void shouldOnlyContinueParentOnceForSameWaitingChildGroup() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse childResponse = mock(LiteflowResponse.class);
        LiteflowResponse parentResponse = mock(LiteflowResponse.class);

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-worker", "u1", "s1", "hello");
        childState.moveToNode("childFinalCmp");
        childState.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-child");

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "hello");
        parentState.moveToNode("parentContinueCmp");

        AgentFlowContext childContext = new AgentFlowContext();
        childContext.setState(childState);
        AgentFlowContext parentContext = new AgentFlowContext();
        parentContext.setState(parentState);

        when(runtimeService.restoreState("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("child-worker"), same(childState), eq(AgentFlowContext.class)))
                .thenReturn(childResponse);
        when(childResponse.isSuccess()).thenReturn(true);
        when(childResponse.getContextBean(AgentFlowContext.class)).thenReturn(childContext);
        when(runtimeService.toResponse("child-run-1")).thenReturn(new AgentResponse(
                "child-run-1",
                "child-worker",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                "child-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "parentDispatchChildCmp",
                "child-run",
                null,
                null,
                "parallel-group",
                now);
        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(relation));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parentDispatchChildCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1")));
        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "childFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);
        when(flowExecutor.execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class)))
                .thenReturn(parentResponse);
        when(parentResponse.isSuccess()).thenReturn(true);
        when(parentResponse.getContextBean(AgentFlowContext.class)).thenReturn(parentContext);
        when(runtimeService.toResponse("parent-run-1")).thenReturn(new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.COMPLETED,
                "parentContinueCmp",
                "parent-done",
                null,
                null,
                List.of()));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService, waitingChildParentStateLoader, publisher);

        gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));
        gateway.resume("child-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        verify(waitingChildParentStateLoader, times(1)).restore("parent-run-1", "child-run-1");
        verify(flowExecutor, times(1)).execute2Resp(eq("parent-main"), same(parentState), eq(AgentFlowContext.class));
    }

    @Test
    void shouldNotLetNestedWaitingGroupAdvanceRootWhenSiblingAlreadyCompletedButChildStillWaiting() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse grandchildResponse = mock(LiteflowResponse.class);

        AgentState grandchildState = new AgentState();
        grandchildState.bindRunContext("grandchild-run-2", "grandchild-worker", "u1", "s1", "hello");
        grandchildState.moveToNode("grandchildFinalCmp");

        AgentFlowContext grandchildContext = new AgentFlowContext();
        grandchildContext.setState(grandchildState);

        when(runtimeService.restoreState("grandchild-run-2", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(grandchildState);
        when(flowExecutor.execute2Resp(eq("grandchild-worker"), same(grandchildState), eq(AgentFlowContext.class)))
                .thenReturn(grandchildResponse);
        when(grandchildResponse.isSuccess()).thenReturn(true);
        when(grandchildResponse.getContextBean(AgentFlowContext.class)).thenReturn(grandchildContext);
        when(runtimeService.toResponse("grandchild-run-2")).thenReturn(new AgentResponse(
                "grandchild-run-2",
                "grandchild-worker",
                AgentRunStatus.COMPLETED,
                "grandchildFinalCmp",
                "grandchild-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        AgentRunRelationRecord grandchildToChild = new AgentRunRelationRecord(
                "grandchild-run-2",
                "child-run-a",
                "root-run-1",
                "agent-child-a",
                "agent-grandchild-2",
                "childDispatchCmp",
                "child-run",
                null,
                null,
                "child-a-group",
                now);
        AgentRunRelationRecord childToRoot = new AgentRunRelationRecord(
                "child-run-a",
                "root-run-1",
                "root-run-1",
                "agent-root",
                "agent-child-a",
                "rootDispatchCmp",
                "child-run",
                null,
                null,
                "root-group",
                now.plusSeconds(1));

        when(runtimeService.findRunRelation("grandchild-run-2")).thenReturn(Optional.of(grandchildToChild));
        when(runtimeService.findRunRelation("child-run-a")).thenReturn(Optional.of(childToRoot));
        when(runtimeService.findRunRelation("root-run-1")).thenReturn(Optional.empty());

        // 第一次查看 child-a：仍在等待另一个 grandchild，因此 root 不能被提前恢复。
        when(runtimeService.getRunView("child-run-a")).thenReturn(
                new AgentRunView("child-run-a", "child-a-workflow", "u1", "s1", AgentRunStatus.WAITING_CHILD,
                        "childDispatchCmp", null, null, now, now, null,
                        List.of("grandchild-run-1", "grandchild-run-2")),
                new AgentRunView("child-run-a", "child-a-workflow", "u1", "s1", AgentRunStatus.COMPLETED,
                        "childAfterCmp", "child-a-done", null, now, now.plusSeconds(2), null, List.of()));
        when(runtimeService.getRunView("grandchild-run-1")).thenReturn(new AgentRunView(
                "grandchild-run-1",
                "grandchild-worker",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "grandchildWaitCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("grandchild-run-2")).thenReturn(new AgentRunView(
                "grandchild-run-2",
                "grandchild-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "grandchildFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("root-run-1")).thenReturn(new AgentRunView(
                "root-run-1",
                "root-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "rootDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-a", "child-run-b")));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
                waitingChildParentStateLoader, publisher);

        gateway.resume("grandchild-run-2", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        // child-a 自己的 waiting group 还未收齐时，不允许恢复 child，更不允许把 root 提前推进。
        verify(waitingChildParentStateLoader, never()).restore("child-run-a", "grandchild-run-2");
        verify(waitingChildParentStateLoader, never()).restore("root-run-1", "child-run-a");
        verify(flowExecutor, never()).execute2Resp(eq("child-a-workflow"), any(), eq(AgentFlowContext.class));
        verify(flowExecutor, never()).execute2Resp(eq("root-workflow"), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldKeepDispatchGroupIsolationBetweenRootGroupAndNestedChildGroup() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse grandchildResponse = mock(LiteflowResponse.class);

        AgentState grandchildState = new AgentState();
        grandchildState.bindRunContext("grandchild-run-1", "grandchild-worker", "u1", "s1", "hello");
        grandchildState.moveToNode("grandchildFinalCmp");

        AgentFlowContext grandchildContext = new AgentFlowContext();
        grandchildContext.setState(grandchildState);

        when(runtimeService.restoreState("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")))).thenReturn(grandchildState);
        when(flowExecutor.execute2Resp(eq("grandchild-worker"), same(grandchildState), eq(AgentFlowContext.class)))
                .thenReturn(grandchildResponse);
        when(grandchildResponse.isSuccess()).thenReturn(true);
        when(grandchildResponse.getContextBean(AgentFlowContext.class)).thenReturn(grandchildContext);
        when(runtimeService.toResponse("grandchild-run-1")).thenReturn(new AgentResponse(
                "grandchild-run-1",
                "grandchild-worker",
                AgentRunStatus.COMPLETED,
                "grandchildFinalCmp",
                "grandchild-done",
                null,
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 11, 0);
        AgentRunRelationRecord grandchildToChild = new AgentRunRelationRecord(
                "grandchild-run-1",
                "child-run-a",
                "root-run-1",
                "agent-child-a",
                "agent-grandchild-1",
                "childDispatchCmp",
                "child-run",
                null,
                null,
                "child-a-group",
                now);

        when(runtimeService.findRunRelation("grandchild-run-1")).thenReturn(Optional.of(grandchildToChild));
        when(runtimeService.getRunView("child-run-a")).thenReturn(new AgentRunView(
                "child-run-a",
                "child-a-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("grandchild-run-1", "grandchild-run-2")));
        when(runtimeService.getRunView("grandchild-run-1")).thenReturn(new AgentRunView(
                "grandchild-run-1",
                "grandchild-worker",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "grandchildFinalCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));
        when(runtimeService.getRunView("grandchild-run-2")).thenReturn(new AgentRunView(
                "grandchild-run-2",
                "grandchild-worker",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "grandchildWaitCmp",
                null,
                null,
                now,
                now,
                null,
                List.of()));

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
                waitingChildParentStateLoader, publisher);

        gateway.resume("grandchild-run-1", ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual")));

        // child 层 waiting group 还没完成时，不允许把 root 组错误地拿出来推进。
        verify(waitingChildParentStateLoader, never()).restore("root-run-1", "child-run-a");
    }

    @Test
    void shouldCascadeToolApprovalFailureThroughChildBeforeRoot() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        WaitingChildParentStateLoader waitingChildParentStateLoader = mock(WaitingChildParentStateLoader.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);
        LiteflowResponse liteflowResponse = mock(LiteflowResponse.class);

        AgentState grandchildState = new AgentState();
        grandchildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "hello");
        grandchildState.moveToNode("grandchildApprovalCmp");

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "child input");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-1");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "parent-main", "u1", "s1", "root input");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(grandchildState);

        ResumeCommand approvalCommand = ResumeCommand.approval(
                org.dw.ai.api.model.ApprovalDecision.APPROVED,
                Map.of("source", "manual"));
        when(runtimeService.restoreState("grandchild-run-1", approvalCommand)).thenReturn(grandchildState);
        when(flowExecutor.execute2Resp(eq("grandchild-workflow"), same(grandchildState), eq(AgentFlowContext.class)))
                .thenReturn(liteflowResponse);
        when(liteflowResponse.isSuccess()).thenReturn(false);
        when(liteflowResponse.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);
        when(liteflowResponse.getCause()).thenReturn(new IllegalStateException("tool failure"));
        when(runtimeService.toResponse("grandchild-run-1")).thenReturn(new AgentResponse(
                "grandchild-run-1",
                "grandchild-workflow",
                AgentRunStatus.FAILED,
                "grandchildApprovalCmp",
                null,
                "tool failure",
                null,
                List.of()));

        LocalDateTime now = LocalDateTime.of(2026, 4, 12, 10, 0);
        when(runtimeService.findRunRelation("grandchild-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "grandchild-run-1",
                "child-run-1",
                "parent-run-1",
                "agent-child",
                "agent-grandchild",
                "childDispatchCmp",
                "child-run",
                null,
                null,
                null,
                now)));
        when(runtimeService.findRunRelation("child-run-1")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "parent-run-1",
                "agent-parent",
                "agent-child",
                "routerDispatchCmp",
                "child-run",
                null,
                null,
                null,
                now.plusSeconds(1))));
        when(runtimeService.findRunRelation("parent-run-1")).thenReturn(Optional.empty());

        when(runtimeService.getRunView("child-run-1")).thenReturn(new AgentRunView(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("grandchild-run-1")));
        when(runtimeService.getRunView("parent-run-1")).thenReturn(new AgentRunView(
                "parent-run-1",
                "parent-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                now,
                now,
                null,
                List.of("child-run-1")));

        when(waitingChildParentStateLoader.restore("child-run-1", "grandchild-run-1")).thenReturn(childState);
        when(waitingChildParentStateLoader.restore("parent-run-1", "child-run-1")).thenReturn(parentState);

        AgentResponse childFailureResponse = new AgentResponse(
                "child-run-1",
                "child-workflow",
                AgentRunStatus.FAILED,
                "childDispatchCmp",
                null,
                "tool failure",
                null,
                List.of());
        when(runtimeService.toResponse("child-run-1")).thenReturn(childFailureResponse);
        AgentResponse parentFailureResponse = new AgentResponse(
                "parent-run-1",
                "parent-main",
                AgentRunStatus.FAILED,
                "routerDispatchCmp",
                null,
                "tool failure",
                null,
                List.of());
        when(runtimeService.toResponse("parent-run-1")).thenReturn(parentFailureResponse);

        LiteflowAgentGateway gateway = new LiteflowAgentGateway(flowExecutor, runtimeService,
                waitingChildParentStateLoader, publisher);

        gateway.resume("grandchild-run-1", approvalCommand);

        ArgumentCaptor<AgentState> failedStateCaptor = ArgumentCaptor.forClass(AgentState.class);
        verify(runtimeService, atLeast(3)).fail(failedStateCaptor.capture(), any());
        List<AgentState> failedStates = failedStateCaptor.getAllValues();
        assertThat(failedStates.get(1).getRunId()).isEqualTo("child-run-1");
        assertThat(failedStates.get(2).getRunId()).isEqualTo("parent-run-1");
        verify(waitingChildParentStateLoader).restore("child-run-1", "grandchild-run-1");
        verify(waitingChildParentStateLoader).restore("parent-run-1", "child-run-1");
    }

}
