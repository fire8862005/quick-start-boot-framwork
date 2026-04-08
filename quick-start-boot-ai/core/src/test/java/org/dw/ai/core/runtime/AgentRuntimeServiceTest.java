package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 运行时恢复行为测试。
 */
class AgentRuntimeServiceTest {

    @Test
    void shouldRejectResumeWhenRunAlreadyCompleted() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        when(runStore.findRun("run-completed")).thenReturn(java.util.Optional.of(new AgentRunRecord(
                "run-completed", "wf-1", "u1", "s1", AgentRunStatus.COMPLETED,
                "agentFinalizeCmp", "done", null, LocalDateTime.now(), LocalDateTime.now())));

        assertThatThrownBy(() -> service.restoreState("run-completed", ResumeCommand.manual(Map.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("当前运行状态不允许恢复");

        verifyNoInteractions(checkpointStore, jsonOperations);
    }

    @Test
    void shouldGenerateRootAgentIdentityWhenRequestDoesNotProvideOne() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        AgentRequest request = new AgentRequest("wf-1", "u1", "s1", "hello",
                Map.of(org.dw.ai.api.constant.AgentRequestMetadataKeys.INTERNAL_RUN_ID, "run-1"));

        AgentState state = service.initializeState(request);

        assertThat(state.getRunId()).isEqualTo("run-1");
        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.AGENT_ID))
                .isEqualTo("agent:run-1:root");
        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.ROOT_AGENT_ID))
                .isEqualTo("agent:run-1:root");
        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.PARENT_AGENT_ID))
                .isNull();
    }

    @Test
    void shouldApplyExplicitParentAndRootAgentIdentityWhenProvided() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        AgentRequest request = new AgentRequest("wf-1", "u1", "s1", "hello",
                Map.of(
                        org.dw.ai.api.constant.AgentRequestMetadataKeys.INTERNAL_RUN_ID, "run-1",
                        org.dw.ai.api.constant.AgentRequestMetadataKeys.AGENT_ID, "agent-1",
                        org.dw.ai.api.constant.AgentRequestMetadataKeys.PARENT_AGENT_ID, "agent-parent",
                        org.dw.ai.api.constant.AgentRequestMetadataKeys.ROOT_AGENT_ID, "agent-root"));

        AgentState state = service.initializeState(request);

        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.AGENT_ID)).isEqualTo("agent-1");
        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent-parent");
        assertThat(state.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent-root");
    }

    @Test
    void shouldRestoreAgentIdentityFromSnapshot() {
        AgentState restoredState = new AgentState();
        restoredState.bindRunContext("run-1", "wf-1", "u1", "s1", null);
        restoredState.putAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.AGENT_ID, "agent-1");
        restoredState.putAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.PARENT_AGENT_ID, "agent-parent");
        restoredState.putAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.ROOT_AGENT_ID, "agent-root");

        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(restoredState);
        assertThat(snapshot.agentId()).isEqualTo("agent-1");
        assertThat(snapshot.parentAgentId()).isEqualTo("agent-parent");
        assertThat(snapshot.rootAgentId()).isEqualTo("agent-root");
        AgentState actual = snapshot.toState();

        assertThat(actual.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.AGENT_ID)).isEqualTo("agent-1");
        assertThat(actual.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent-parent");
        assertThat(actual.getAttribute(org.dw.ai.api.constant.AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent-root");
    }

    @Test
    void shouldMarkStateAsResumingWhenRunCanResume() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        AgentState restoredState = new AgentState();
        restoredState.bindRunContext("run-interrupted", "wf-1", "u1", "s1", null);
        restoredState.replacePendingToolCalls(java.util.List.of(new AgentToolCallRequest("tool-1", "echo", "{}")));
        restoredState.markNodeCompleted("node-1");
        restoredState.recordIfRoute("if-node", true);
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(restoredState);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "run-interrupted", "wf-1", "node-1", 1L,
                "{\"runId\":\"run-interrupted\"}", LocalDateTime.now());
        when(runStore.findRun("run-interrupted")).thenReturn(java.util.Optional.of(new AgentRunRecord(
                "run-interrupted", "wf-1", "u1", "s1", AgentRunStatus.INTERRUPTED,
                "node-1", null, null, LocalDateTime.now(), LocalDateTime.now())));
        when(checkpointStore.findLatest("run-interrupted")).thenReturn(java.util.Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        AgentState actual = service.restoreState("run-interrupted", ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(actual.isResuming()).isTrue();
        assertThat(actual.getResumeCommand()).isEqualTo(ResumeCommand.manual(Map.of("source", "manual")));
        assertThat(actual.snapshotPendingToolCalls()).hasSize(1);
        assertThat(actual.snapshotCompletedNodeVisitCounts()).containsEntry("node-1", 1);
        assertThat(actual.getRecordedIfRoute("if-node", 0)).isTrue();
    }

    @Test
    void shouldPersistCheckpointUsingSnapshotModel() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", null, null, null);
        state.moveToNode("node-1");
        state.appendMessage(new org.dw.ai.api.model.AgentMessage(
                org.dw.ai.api.model.AgentMessageRole.USER, "hello"));
        when(jsonOperations.toJson(any(AgentStateSnapshot.class))).thenReturn("{\"runId\":\"run-1\"}");

        service.saveCheckpoint(state);

        verify(jsonOperations).toJson(any(AgentStateSnapshot.class));
        verify(checkpointStore).save(any(AgentCheckpoint.class));
        assertThat(state.getCheckpointSequence()).isEqualTo(1L);
    }

}
