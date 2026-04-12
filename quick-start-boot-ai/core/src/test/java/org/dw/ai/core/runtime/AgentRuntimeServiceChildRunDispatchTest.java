package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ApprovalRequest;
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
    void shouldInitializeRootRunIdFromRequestedRunId() {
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

        AgentRequest request = new AgentRequest(
                "router-main",
                "u1",
                "s1",
                "hello",
                Map.of(AgentRequestMetadataKeys.INTERNAL_RUN_ID, "root-run-1"));

        AgentState state = runtimeService.initializeState(request);

        assertThat(state.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID)).isEqualTo("root-run-1");
    }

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
    void shouldPropagateRootRunAndIdentityAcrossGrandChildRun() {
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

        AgentState root = new AgentState();
        root.bindRunContext("root-run-1", "router-main", "u1", "s1", "input");
        root.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:root");
        root.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:root");
        root.putAttribute(AgentStateAttributeKeys.ROOT_RUN_ID, "root-run-1");

        AgentState child = runtimeService.initializeChildRunState(root,
                new AgentChildExecutionRequest("child-workflow", "child input", "worker"));
        AgentState grandChild = runtimeService.initializeChildRunState(child,
                new AgentChildExecutionRequest("grand-workflow", "grand input", "reviewer"));

        assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID)).isEqualTo("root-run-1");
        assertThat(grandChild.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID)).isEqualTo("root-run-1");
        assertThat(grandChild.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:root");
        assertThat(grandChild.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID))
                .isEqualTo(child.getAttribute(AgentStateAttributeKeys.AGENT_ID));
    }

    @Test
    void shouldFallbackRootRunIdToParentRunIdWhenParentRootRunMissing() {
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

        assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID)).isEqualTo("parent-run-1");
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
                List.of());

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
    void shouldMarkParentWaitingChildrenWithDispatchGroup() {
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

        List<String> childRunIds = List.of("child-run-1", "child-run-2");
        runtimeService.markWaitingChildren(parent, childRunIds, "dispatch-group-1", "agent:child", "routerDispatchCmp");

        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS)).containsExactlyElementsOf(childRunIds);
        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_GROUP_ID)).isEqualTo("dispatch-group-1");
        assertThat(parent.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-1");
        ArgumentCaptor<AgentRunRecord> runRecordCaptor = ArgumentCaptor.forClass(AgentRunRecord.class);
        verify(runStore).updateRun(runRecordCaptor.capture());
        assertThat(runRecordCaptor.getValue().status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
    }

    @Test
    void shouldFallbackToLegacyWaitingChildRunIdWhenCollectionMissing() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord runRecord = new AgentRunRecord(
                "parent-run-legacy",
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
        state.bindRunContext("parent-run-legacy", "router-main", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-legacy");
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-legacy", "parent-run-legacy", "router-main", null, 1L,
                "{\"runId\":\"parent-run-legacy\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-legacy")).thenReturn(Optional.of(runRecord));
        when(checkpointStore.findLatest("parent-run-legacy")).thenReturn(Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        AgentRunView runView = runtimeService.getRunView("parent-run-legacy");

        assertThat(runView.waitingChildRunIds()).containsExactly("child-run-legacy");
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
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));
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
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));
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
    void shouldPointToDeepestGrandChildWhenNestedWaitingChildExists() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord rootRunRecord = new AgentRunRecord(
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
        AgentRunRecord childRunRecord = new AgentRunRecord(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 2),
                LocalDateTime.of(2026, 4, 10, 10, 3));
        AgentRunRecord grandChildRunRecord = new AgentRunRecord(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.INTERRUPTED,
                "grandchildInterruptCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 4),
                LocalDateTime.of(2026, 4, 10, 10, 5));

        AgentState rootState = new AgentState();
        rootState.bindRunContext("parent-run-1", "router-main", "u1", "s1", "hello");
        rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "hello");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-1");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

        AgentState grandChildState = new AgentState();
        grandChildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "hello");

        AgentCheckpoint rootCheckpoint = new AgentCheckpoint("cp-root", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());
        AgentCheckpoint childCheckpoint = new AgentCheckpoint("cp-child", "child-run-1", "child-workflow", null, 1L,
                "{\"runId\":\"child-run-1\"}", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint = new AgentCheckpoint("cp-grandchild", "grandchild-run-1",
                "grandchild-workflow", null, 1L, "{\"runId\":\"grandchild-run-1\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(rootRunRecord));
        when(runStore.findRun("child-run-1")).thenReturn(Optional.of(childRunRecord));
        when(runStore.findRun("grandchild-run-1")).thenReturn(Optional.of(grandChildRunRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(rootCheckpoint));
        when(checkpointStore.findLatest("child-run-1")).thenReturn(Optional.of(childCheckpoint));
        when(checkpointStore.findLatest("grandchild-run-1")).thenReturn(Optional.of(grandChildCheckpoint));
        when(jsonOperations.fromJson(rootCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(rootState));
        when(jsonOperations.fromJson(childCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(childState));
        when(jsonOperations.fromJson(grandChildCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(grandChildState));

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-1");
    }

    @Test
    void shouldPointToDeepestGrandChildApprovalWhenNestedWaitingChildExists() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        LocalDateTime now = LocalDateTime.of(2026, 4, 10, 10, 0);
        AgentRunRecord parentRunRecord = new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                now,
                now);
        AgentRunRecord childRunRecord = new AgentRunRecord(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now.plusMinutes(1),
                now.plusMinutes(1));
        AgentRunRecord grandChildRunRecord = new AgentRunRecord(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_APPROVAL,
                "grandchildApprovalCmp",
                null,
                null,
                now.plusMinutes(2),
                now.plusMinutes(2));

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "router-main", "u1", "s1", "root input");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "child input");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-1");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

        AgentState grandChildState = new AgentState();
        grandChildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "grandchild input");
        grandChildState.moveToNode("grandchildApprovalCmp");

        AgentCheckpoint parentCheckpoint = new AgentCheckpoint("cp-parent-appr", "parent-run-1", "router-main", null, 1L,
                "snapshot-parent-appr", LocalDateTime.now());
        AgentCheckpoint childCheckpoint = new AgentCheckpoint("cp-child-appr", "child-run-1", "child-workflow", null, 1L,
                "snapshot-child-appr", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint = new AgentCheckpoint("cp-grandchild-appr", "grandchild-run-1",
                "grandchild-workflow", null, 1L, "snapshot-grandchild-appr", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(parentRunRecord));
        when(runStore.findRun("child-run-1")).thenReturn(Optional.of(childRunRecord));
        when(runStore.findRun("grandchild-run-1")).thenReturn(Optional.of(grandChildRunRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(parentCheckpoint));
        when(checkpointStore.findLatest("child-run-1")).thenReturn(Optional.of(childCheckpoint));
        when(checkpointStore.findLatest("grandchild-run-1")).thenReturn(Optional.of(grandChildCheckpoint));
        when(jsonOperations.fromJson(parentCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(parentState));
        when(jsonOperations.fromJson(childCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(childState));
        when(jsonOperations.fromJson(grandChildCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(grandChildState));

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-1");
        assertThatThrownBy(() -> runtimeService.restoreState("child-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-1");
    }

    @Test
    void shouldReportDeepestToolApprovalTargetForParentAndChildResume() {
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

        LocalDateTime now = LocalDateTime.of(2026, 4, 10, 10, 0);
        AgentRunRecord parentRunRecord = new AgentRunRecord(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                now,
                now);
        AgentRunRecord childRunRecord = new AgentRunRecord(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now.plusMinutes(1),
                now.plusMinutes(1));
        AgentRunRecord grandChildRunRecord = new AgentRunRecord(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_APPROVAL,
                "grandchildApprovalCmp",
                null,
                null,
                now.plusMinutes(2),
                now.plusMinutes(2));

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-1", "router-main", "u1", "s1", "root input");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "child input");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-1");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1"));

        AgentState grandChildState = new AgentState();
        grandChildState.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "grandchild input");
        grandChildState.moveToNode("grandchildApprovalCmp");
        grandChildState.awaitApproval(new ApprovalRequest(
                "tool-appr-1",
                "grandchild-run-1",
                "grandchild-workflow",
                "审批",
                "请授权",
                now,
                Map.of("toolCallId", "tool-call-1")));

        AgentCheckpoint parentCheckpoint = new AgentCheckpoint("cp-parent-appr", "parent-run-1", "router-main", null, 1L,
                "snapshot-parent-appr", LocalDateTime.now());
        AgentCheckpoint childCheckpoint = new AgentCheckpoint("cp-child-appr", "child-run-1", "child-workflow", null, 1L,
                "snapshot-child-appr", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint = new AgentCheckpoint("cp-grandchild-appr", "grandchild-run-1",
                "grandchild-workflow", null, 1L, "snapshot-grandchild-appr", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(parentRunRecord));
        when(runStore.findRun("child-run-1")).thenReturn(Optional.of(childRunRecord));
        when(runStore.findRun("grandchild-run-1")).thenReturn(Optional.of(grandChildRunRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(parentCheckpoint));
        when(checkpointStore.findLatest("child-run-1")).thenReturn(Optional.of(childCheckpoint));
        when(checkpointStore.findLatest("grandchild-run-1")).thenReturn(Optional.of(grandChildCheckpoint));
        when(jsonOperations.fromJson(parentCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(parentState));
        when(jsonOperations.fromJson(childCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(childState));
        when(jsonOperations.fromJson(grandChildCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(grandChildState));

        String expectedMessage = "当前运行正在等待 child run 完成，请恢复子运行: grandchild-run-1";

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(expectedMessage);
        assertThatThrownBy(() -> runtimeService.restoreState("child-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(expectedMessage);
    }

    @Test
    void shouldPointToDeepestGrandChildInterruptedWhenNestedWaitingChildExists() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        LocalDateTime now = LocalDateTime.of(2026, 4, 11, 10, 0);
        AgentRunRecord parentRunRecord = new AgentRunRecord(
                "parent-run-2",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                now,
                now);
        AgentRunRecord childRunRecord = new AgentRunRecord(
                "child-run-2",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                now.plusMinutes(1),
                now.plusMinutes(1));
        AgentRunRecord grandChildRunRecord = new AgentRunRecord(
                "grandchild-run-2",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.INTERRUPTED,
                "grandchildInterruptCmp",
                null,
                null,
                now.plusMinutes(2),
                now.plusMinutes(2));

        AgentState parentState = new AgentState();
        parentState.bindRunContext("parent-run-2", "router-main", "u1", "s1", "root input");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-2");
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-2"));

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-2", "child-workflow", "u1", "s1", "child input");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-2");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-2"));

        AgentState grandChildState = new AgentState();
        grandChildState.bindRunContext("grandchild-run-2", "grandchild-workflow", "u1", "s1", "grandchild input");
        grandChildState.moveToNode("grandchildInterruptCmp");

        AgentCheckpoint parentCheckpoint = new AgentCheckpoint("cp-parent-int", "parent-run-2", "router-main", null, 1L,
                "snapshot-parent-int", LocalDateTime.now());
        AgentCheckpoint childCheckpoint = new AgentCheckpoint("cp-child-int", "child-run-2", "child-workflow", null, 1L,
                "snapshot-child-int", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint = new AgentCheckpoint("cp-grandchild-int", "grandchild-run-2",
                "grandchild-workflow", null, 1L, "snapshot-grandchild-int", LocalDateTime.now());

        when(runStore.findRun("parent-run-2")).thenReturn(Optional.of(parentRunRecord));
        when(runStore.findRun("child-run-2")).thenReturn(Optional.of(childRunRecord));
        when(runStore.findRun("grandchild-run-2")).thenReturn(Optional.of(grandChildRunRecord));
        when(checkpointStore.findLatest("parent-run-2")).thenReturn(Optional.of(parentCheckpoint));
        when(checkpointStore.findLatest("child-run-2")).thenReturn(Optional.of(childCheckpoint));
        when(checkpointStore.findLatest("grandchild-run-2")).thenReturn(Optional.of(grandChildCheckpoint));
        when(jsonOperations.fromJson(parentCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(parentState));
        when(jsonOperations.fromJson(childCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(childState));
        when(jsonOperations.fromJson(grandChildCheckpoint.stateJson(), AgentStateSnapshot.class))
                .thenReturn(AgentStateSnapshot.fromState(grandChildState));

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-2", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-2");
        assertThatThrownBy(() -> runtimeService.restoreState("child-run-2", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-2");
    }

    @Test
    void shouldListAllDeepestGrandchildRunIdsWhenChildWaitsMultipleGrandchildren() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);

        AgentRunRecord rootRunRecord = new AgentRunRecord(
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
        AgentRunRecord childRunRecord = new AgentRunRecord(
                "child-run-1",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "childDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 2),
                LocalDateTime.of(2026, 4, 10, 10, 3));
        AgentRunRecord grandChildRunRecord1 = new AgentRunRecord(
                "grandchild-run-1",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.INTERRUPTED,
                "grandchildInterruptCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 4),
                LocalDateTime.of(2026, 4, 10, 10, 5));
        AgentRunRecord grandChildRunRecord2 = new AgentRunRecord(
                "grandchild-run-2",
                "grandchild-workflow",
                "u1",
                "s1",
                AgentRunStatus.INTERRUPTED,
                "grandchildInterruptCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 6),
                LocalDateTime.of(2026, 4, 10, 10, 7));

        AgentState rootState = new AgentState();
        rootState.bindRunContext("parent-run-1", "router-main", "u1", "s1", "hello");
        rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "child-run-1");
        rootState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1"));

        AgentState childState = new AgentState();
        childState.bindRunContext("child-run-1", "child-workflow", "u1", "s1", "hello");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, "grandchild-run-1");
        childState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("grandchild-run-1", "grandchild-run-2"));

        AgentState grandChildState1 = new AgentState();
        grandChildState1.bindRunContext("grandchild-run-1", "grandchild-workflow", "u1", "s1", "hello");

        AgentState grandChildState2 = new AgentState();
        grandChildState2.bindRunContext("grandchild-run-2", "grandchild-workflow", "u1", "s1", "hello");

        AgentCheckpoint rootCheckpoint = new AgentCheckpoint("cp-root", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());
        AgentCheckpoint childCheckpoint = new AgentCheckpoint("cp-child", "child-run-1", "child-workflow", null, 1L,
                "{\"runId\":\"child-run-1\"}", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint1 = new AgentCheckpoint("cp-grandchild-1", "grandchild-run-1",
                "grandchild-workflow", null, 1L, "{\"runId\":\"grandchild-run-1\"}", LocalDateTime.now());
        AgentCheckpoint grandChildCheckpoint2 = new AgentCheckpoint("cp-grandchild-2", "grandchild-run-2",
                "grandchild-workflow", null, 1L, "{\"runId\":\"grandchild-run-2\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(rootRunRecord));
        when(runStore.findRun("child-run-1")).thenReturn(Optional.of(childRunRecord));
        when(runStore.findRun("grandchild-run-1")).thenReturn(Optional.of(grandChildRunRecord1));
        when(runStore.findRun("grandchild-run-2")).thenReturn(Optional.of(grandChildRunRecord2));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(rootCheckpoint));
        when(checkpointStore.findLatest("child-run-1")).thenReturn(Optional.of(childCheckpoint));
        when(checkpointStore.findLatest("grandchild-run-1")).thenReturn(Optional.of(grandChildCheckpoint1));
        when(checkpointStore.findLatest("grandchild-run-2")).thenReturn(Optional.of(grandChildCheckpoint2));
        when(jsonOperations.fromJson(rootCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(rootState));
        when(jsonOperations.fromJson(childCheckpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(childState));
        when(jsonOperations.fromJson(grandChildCheckpoint1.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(grandChildState1));
        when(jsonOperations.fromJson(grandChildCheckpoint2.stateJson(), AgentStateSnapshot.class)).thenReturn(
                AgentStateSnapshot.fromState(grandChildState2));

        assertThatThrownBy(() -> runtimeService.restoreState("parent-run-1", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("grandchild-run-1")
                .hasMessageContaining("grandchild-run-2");
    }

    @Test
    void shouldPersistWaitingChildRunIdsInSnapshot() {
        AgentState state = new AgentState();
        state.bindRunContext("parent-run-1", "router-main", "u1", "s1", "record");
        state.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS, List.of("child-run-1", "child-run-2"));

        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);

        assertThat(snapshot.attributes()).containsEntry("waitingChildRunIds", List.of("child-run-1", "child-run-2"));
    }
}
