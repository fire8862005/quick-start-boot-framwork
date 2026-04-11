package org.dw.ai.orchestration.liteflow.runtime;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.core.runtime.AgentStateSnapshot;
import org.junit.jupiter.api.Test;

import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WaitingChildParentStateLoaderTest {

    @Test
    void shouldRestoreWaitingChildParentStateForInternalContinuation() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        WaitingChildParentStateLoader loader = new WaitingChildParentStateLoader(runStore, checkpointStore,
                jsonOperations);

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
        state.markNodeCompleted("prepareCmp");
        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "parent-run-1", "router-main", null, 1L,
                "{\"runId\":\"parent-run-1\"}", LocalDateTime.now());

        when(runStore.findRun("parent-run-1")).thenReturn(Optional.of(runRecord));
        when(checkpointStore.findLatest("parent-run-1")).thenReturn(Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class)).thenReturn(snapshot);

        AgentState restored = loader.restore("parent-run-1", "child-run-1");

        assertThat(restored.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID)).isEqualTo("child-run-1");
        assertThat(restored.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS)).containsExactly("child-run-1");
        assertThat(restored.tryConsumeHistoricalNodeVisit("prepareCmp")).isZero();
    }
}
