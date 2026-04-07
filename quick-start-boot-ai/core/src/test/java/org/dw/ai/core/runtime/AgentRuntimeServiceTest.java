package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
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
    void shouldMarkStateAsResumingWhenRunCanResume() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService service = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        AgentState restoredState = new AgentState();
        restoredState.setRunId("run-interrupted");
        AgentCheckpoint checkpoint = new AgentCheckpoint("cp-1", "run-interrupted", "wf-1", "node-1", 1L,
                "{\"runId\":\"run-interrupted\"}", LocalDateTime.now());
        when(runStore.findRun("run-interrupted")).thenReturn(java.util.Optional.of(new AgentRunRecord(
                "run-interrupted", "wf-1", "u1", "s1", AgentRunStatus.INTERRUPTED,
                "node-1", null, null, LocalDateTime.now(), LocalDateTime.now())));
        when(checkpointStore.findLatest("run-interrupted")).thenReturn(java.util.Optional.of(checkpoint));
        when(jsonOperations.fromJson(checkpoint.stateJson(), AgentState.class)).thenReturn(restoredState);

        AgentState actual = service.restoreState("run-interrupted", ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(actual.isResuming()).isTrue();
        assertThat(actual.getResumeCommand()).isEqualTo(ResumeCommand.manual(Map.of("source", "manual")));
    }

}
