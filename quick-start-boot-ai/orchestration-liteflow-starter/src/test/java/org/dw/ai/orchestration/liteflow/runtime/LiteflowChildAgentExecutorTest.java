package org.dw.ai.orchestration.liteflow.runtime;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.List;
import java.util.Optional;

import org.dw.ai.api.constant.AgentChildExecutionMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证子 agent 执行器在异常与事件发布抖动下仍能保持生命周期语义完整。
 */
class LiteflowChildAgentExecutorTest {

    @Test
    void shouldPublishAgentFailedWhenFlowExecutorThrowsUnexpectedException() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        AgentState childState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class)))
                .thenThrow(new IllegalStateException("boom"));

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        assertThatThrownBy(() -> executor.execute(parentState, request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("boom");

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher, times(4)).publish(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues())
                .extracting(AgentStreamEvent::eventType)
                .containsExactly(
                        AgentStreamEventType.AGENT_SPAWNED,
                        AgentStreamEventType.AGENT_HANDOFF,
                        AgentStreamEventType.AGENT_STARTED,
                        AgentStreamEventType.AGENT_FAILED);
    }

    @Test
    void shouldIgnorePublisherFailureAndStillReturnChildResponse() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        AgentState childState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        AgentState completedState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        completedState.moveToNode("workerReplyCmp");
        completedState.updateOutputText("worker-finished");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(completedState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(true);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);
        org.mockito.Mockito.doThrow(new IllegalStateException("publish failed")).when(publisher).publish(org.mockito.ArgumentMatchers.any());

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        AgentChildDispatchResult result = executor.execute(parentState, request);

        assertThat(result.parentRunId()).isEqualTo("parent-run-1");
        assertThat(result.childAgentId()).isEqualTo("agent:child-run-1:worker-1");
        assertThat(result.childResponse().runId()).isEqualTo("child-run-1");
        assertThat(result.childResponse().status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(result.childResponse().outputText()).isEqualTo("worker-finished");
    }

    @Test
    void shouldAllowMissingAgentRoleWithoutBreakingLifecyclePublish() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        AgentState childState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:child-1",
                "agent:parent-run-1:planner", "agent:root");
        AgentState completedState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:child-1",
                "agent:parent-run-1:planner", "agent:root");
        completedState.moveToNode("workerReplyCmp");
        completedState.updateOutputText("worker-finished");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", null);

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(completedState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(true);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        AgentChildDispatchResult result = executor.execute(parentState, request);

        assertThat(result.childResponse().status()).isEqualTo(AgentRunStatus.COMPLETED);
        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher, times(4)).publish(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues().get(0).payload())
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("agentRole", "child");
    }

    @Test
    void shouldCarryRouteMetadataForSpawnedAndHandoffLifecycleEvents() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        AgentState childState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        AgentState completedState = buildState("child-run-1", "worker-analysis", "agent:child-run-1:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        completedState.moveToNode("workerReplyCmp");
        completedState.updateOutputText("worker-finished");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest(
                "worker-analysis",
                "summarize user intent",
                "worker",
                Map.of(
                        AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "plannerSpawnWorkerCmp",
                        AgentChildExecutionMetadataKeys.ROUTE_KEY, "analysis",
                        AgentChildExecutionMetadataKeys.SPECIALIST_KIND, "reasoner"));

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(completedState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(true);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);
        AgentChildDispatchResult result = executor.execute(parentState, request);
        assertThat(result.childResponse().status()).isEqualTo(AgentRunStatus.COMPLETED);

        ArgumentCaptor<AgentStreamEvent> eventCaptor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(publisher, times(4)).publish(eventCaptor.capture());
        List<AgentStreamEvent> events = eventCaptor.getAllValues();

        AgentStreamEvent spawnedEvent = events.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_SPAWNED)
                .findFirst()
                .orElseThrow();
        assertThat(spawnedEvent.payload())
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("routeNodeId", "plannerSpawnWorkerCmp")
                .containsEntry("routeKey", "analysis")
                .containsEntry("specialistKind", "reasoner");

        AgentStreamEvent handoffEvent = events.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_HANDOFF)
                .findFirst()
                .orElseThrow();
        assertThat(handoffEvent.payload())
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("routeNodeId", "plannerSpawnWorkerCmp")
                .containsEntry("routeKey", "analysis")
                .containsEntry("specialistKind", "reasoner");
    }

    @Test
    void shouldMarkParentWaitingChildWhenChildRunInterrupted() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        parentState.moveToNode("plannerSpawnWorkerCmp");
        AgentState childState = buildState("child-run-9", "worker-analysis", "agent:child-run-9:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest(
                "worker-analysis",
                "summarize user intent",
                "worker",
                Map.of(AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "plannerSpawnWorkerCmp"));

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(childState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(false);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);
        when(response.getCause()).thenReturn(new AgentInterruptException(InterruptType.MANUAL, "child waiting", null));

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        assertThatThrownBy(() -> executor.execute(parentState, request))
                .isInstanceOf(AgentInterruptException.class)
                .extracting(ex -> ((AgentInterruptException) ex).getInterruptType())
                .isEqualTo(InterruptType.MANUAL);
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-9");
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID))
                .isEqualTo("agent:child-run-9:worker-1");
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID))
                .isEqualTo("plannerSpawnWorkerCmp");
    }

    @Test
    void shouldLockParentWaitingChildWhenChildRunsIntoApprovalInterrupt() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        parentState.moveToNode("plannerSpawnWorkerCmp");
        AgentState childState = buildState("child-run-9", "worker-analysis", "agent:child-run-9:worker-1",
                "agent:parent-run-1:planner", "agent:root");
        ApprovalRequest approvalRequest = new ApprovalRequest(
                "approval-1",
                "child-run-9",
                "worker-analysis",
                "child approval required",
                "please approve this child run",
                LocalDateTime.now(),
                Map.of("source", "unit-test"));
        AgentChildExecutionRequest request = new AgentChildExecutionRequest(
                "worker-analysis",
                "summarize user intent",
                "worker",
                Map.of(AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "plannerSpawnWorkerCmp"));

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(childState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(false);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);
        when(response.getCause()).thenReturn(new AgentInterruptException(
                InterruptType.APPROVAL,
                "child approval required",
                approvalRequest));

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        assertThatThrownBy(() -> executor.execute(parentState, request))
                .isInstanceOf(AgentInterruptException.class)
                .extracting(ex -> ((AgentInterruptException) ex).getInterruptType())
                .isEqualTo(InterruptType.MANUAL);

        assertThat(childState.getPendingApproval()).isEqualTo(approvalRequest);
        assertThat(parentState.getPendingApproval()).isNull();
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-9");
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID))
                .isEqualTo("agent:child-run-9:worker-1");
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID))
                .isEqualTo("plannerSpawnWorkerCmp");
        verify(runtimeService).interrupt(childState, InterruptType.APPROVAL, "child approval required");
    }

    @Test
    void shouldReuseCompletedChildRunWhenParentContinuationReplaysDispatchNode() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-9");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID, "agent:child-run-9:worker-1");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID, "plannerSpawnWorkerCmp");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

        AgentResponse childResponse = new AgentResponse(
                "child-run-9",
                "worker-analysis",
                AgentRunStatus.COMPLETED,
                "workerReplyCmp",
                "worker-finished",
                null,
                null,
                List.of());
        when(runtimeService.findRunRelation("child-run-9")).thenReturn(Optional.of(new AgentRunRelationRecord(
                "child-run-9",
                "parent-run-1",
                "parent-run-1",
                "agent:parent-run-1:planner",
                "agent:child-run-9:worker-1",
                "plannerSpawnWorkerCmp",
                "child-run",
                null,
                null,
                java.time.LocalDateTime.now())));
        when(runtimeService.toResponse("child-run-9")).thenReturn(childResponse);

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        AgentChildDispatchResult result = executor.execute(parentState, request);

        assertThat(result.childResponse()).isSameAs(childResponse);
        assertThat(result.childAgentId()).isEqualTo("agent:child-run-9:worker-1");
        assertThat(parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isNull();
        verify(flowExecutor, never()).execute2Resp(any(), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldFailFastWhenWaitingChildRelationMissingDuringParentContinuation() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-1", "planner-main", "agent:parent-run-1:planner", null, "agent:root");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-9");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID, "agent:child-run-9:worker-1");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID, "plannerSpawnWorkerCmp");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

        when(runtimeService.findRunRelation("child-run-9")).thenReturn(Optional.empty());

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);

        assertThatThrownBy(() -> executor.execute(parentState, request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("child-run-9");
        verify(flowExecutor, never()).execute2Resp(any(), any(), eq(AgentFlowContext.class));
    }

    @Test
    void shouldPersistNestedChildRelationWithTopRootRunId() {
        FlowExecutor flowExecutor = mock(FlowExecutor.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        AgentStreamPublisher publisher = mock(AgentStreamPublisher.class);

        AgentState parentState = buildState("parent-run-2", "planner-main", "agent:parent-run-2:planner",
                "agent:root-planner", "agent:root-planner");
        parentState.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");
        AgentState childState = buildState("child-run-10", "worker-analysis", "agent:child-run-10:worker-1",
                "agent:parent-run-2:planner", "agent:root-planner");
        childState.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");
        AgentState completedState = buildState("child-run-10", "worker-analysis", "agent:child-run-10:worker-1",
                "agent:parent-run-2:planner", "agent:root-planner");
        completedState.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");
        completedState.moveToNode("workerReplyCmp");
        completedState.updateOutputText("worker-finished");
        AgentChildExecutionRequest request = new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker");

        LiteflowResponse response = mock(LiteflowResponse.class);
        AgentFlowContext flowContext = new AgentFlowContext();
        flowContext.setState(completedState);

        when(runtimeService.initializeChildRunState(same(parentState), eq(request))).thenReturn(childState);
        when(flowExecutor.execute2Resp(eq("worker-analysis"), same(childState), eq(AgentFlowContext.class))).thenReturn(response);
        when(response.isSuccess()).thenReturn(true);
        when(response.getContextBean(AgentFlowContext.class)).thenReturn(flowContext);

        LiteflowChildAgentExecutor executor = new LiteflowChildAgentExecutor(flowExecutor, runtimeService, publisher);
        AgentChildDispatchResult result = executor.execute(parentState, request);

        ArgumentCaptor<AgentRunRelationRecord> relationCaptor = ArgumentCaptor.forClass(AgentRunRelationRecord.class);
        verify(runtimeService).saveRunRelation(relationCaptor.capture());
        assertThat(relationCaptor.getValue().parentRunId()).isEqualTo("parent-run-2");
        assertThat(relationCaptor.getValue().rootRunId()).isEqualTo("root-run-1");
        assertThat(relationCaptor.getValue().rootRunId())
                .isEqualTo(parentState.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID));
        assertThat(relationCaptor.getValue().rootRunId()).isNotEqualTo(parentState.getRunId());
        assertThat(result.rootRunId()).isEqualTo("root-run-1");
    }

    private static AgentState buildState(String runId,
                                         String workflowId,
                                         String agentId,
                                         String parentAgentId,
                                         String rootAgentId) {
        AgentState state = new AgentState();
        state.bindRunContext(runId, workflowId, "u1", "s1", "input");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, agentId);
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, parentAgentId);
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, rootAgentId);
        state.moveToNode("plannerSpawnWorkerCmp");
        return state;
    }
}
