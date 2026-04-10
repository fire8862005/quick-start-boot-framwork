package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Optional;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentRuntimeServiceChildRunDispatchTest {

    @Test
    void shouldInitializeChildRunStateWithIndependentRunId() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(
                runStore,
                checkpointStore,
                observer,
                jsonOperations,
                new AgentIdentityAllocator());

        AgentState parent = new AgentState();
        parent.bindRunContext("parent-run-1", "router-main", "u1", "s1", "input");
        parent.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:parent");
        parent.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:root");

        AgentState child = runtimeService.initializeChildRunState(parent,
                new AgentChildExecutionRequest("time-specialist", "帮我查时间", "time-specialist"));

        assertThat(child.getRunId()).isNotBlank().isNotEqualTo("parent-run-1");
        assertThat(child.getWorkflowId()).isEqualTo("time-specialist");
        assertThat(child.getOwnerId()).isEqualTo("u1");
        assertThat(child.getSessionId()).isEqualTo("s1");
        assertThat(child.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:parent");
        assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:root");
    }

    @Test
    void shouldMarkParentWaitingChildWhenChildInterrupts() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(
                runStore,
                checkpointStore,
                observer,
                jsonOperations,
                new AgentIdentityAllocator());

        AgentState parent = new AgentState();
        parent.bindRunContext("parent-run-1", "router-main", "u1", "s1", "input");
        parent.moveToNode("routerDispatchCmp");
        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.RUNNING,
                "routerDispatchCmp",
                null,
                null,
                LocalDateTime.now(),
                LocalDateTime.now())));

        AgentResponse childInterrupted = new AgentResponse(
                "child-run-1",
                "time-specialist",
                AgentRunStatus.INTERRUPTED,
                "childInterruptCmp",
                null,
                "child waiting",
                null,
                null);

        AgentChildDispatchResult dispatchResult = new AgentChildDispatchResult(
                "agent:child",
                "parent-run-1",
                "agent:parent",
                "root-run-1",
                "agent:root",
                childInterrupted);

        runtimeService.markWaitingChild(parent, dispatchResult);

        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-1");
        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID)).isEqualTo("agent:child");
        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID)).isEqualTo("routerDispatchCmp");
        ArgumentCaptor<AgentRunRecord> runRecordCaptor = ArgumentCaptor.forClass(AgentRunRecord.class);
        verify(runStore).updateRun(runRecordCaptor.capture());
        assertThat(runRecordCaptor.getValue().status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    }

    @Test
    void shouldExposeWaitingChildRunIdInRunViewAndResponse() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord runRecord = new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 1));
        AgentState state = new AgentState();
        state.bindRunContext("parent-run-1", "router-main", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(runRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        AgentRunView runView = runtimeService.getRunView("parent-run-1");

        assertThat(runView.waitingChildRunId()).isEqualTo("child-run-1");
        assertThat(runtimeService.toResponse("parent-run-1").waitingChildRunId()).isEqualTo("child-run-1");
    }

    @Test
    void shouldPointToChildRunWhenResumingWaitingChildParent() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord runRecord = new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 1));
        AgentState state = new AgentState();
        state.bindRunContext("parent-run-1", "router-main", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(runRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("child-run-1");
    }

    @Test
    void shouldRestoreWaitingChildParentStateForInternalContinuation() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord runRecord = new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 1));
        AgentState state = new AgentState();
        state.bindRunContext("parent-run-1", "router-main", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        state.markNodeCompleted("prepareCmp");
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(runRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        AgentState restored = runtimeService.restoreWaitingChildParentState("parent-run-1", "child-run-1");

        assertThat(restored.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-1");
        assertThat(restored.tryConsumeHistoricalNodeVisit("prepareCmp")).isZero();
    }
}
