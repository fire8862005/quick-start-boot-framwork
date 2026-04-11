package org.dw.ai.orchestration.liteflow.runtime;

import java.util.List;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.core.runtime.AgentStateSnapshot;

import quick.start.boot.json.api.JsonOperations;

/**
 * WAITING_CHILD parent continuation 的专用状态恢复器。
 *
 * <p>
 * 这条链路只服务于 LiteFlow 编排层内部的“child 完成后继续 parent”场景，
 * 不复用对外的 resume API，也不再把该恢复入口挂到通用 AgentRuntimeService 的 public 方法上，
 * 避免让外部误以为 parent WAITING_CHILD 可以被直接恢复。
 */
public class WaitingChildParentStateLoader {

    private final RunStore runStore;

    private final CheckpointStore checkpointStore;

    private final JsonOperations jsonOperations;

    public WaitingChildParentStateLoader(RunStore runStore,
                                         CheckpointStore checkpointStore,
                                         JsonOperations jsonOperations) {
        this.runStore = runStore;
        this.checkpointStore = checkpointStore;
        this.jsonOperations = jsonOperations;
    }

    /**
     * 恢复一个仍停在 WAITING_CHILD 的 parent state，供编排层做内部 continuation。
     *
     * @param runId parent run id
     * @param expectedChildRunId 当前已完成的 child run id
     * @return 可继续执行的 parent state
     */
    public AgentState restore(String runId, String expectedChildRunId) {
        AgentRunRecord runRecord = this.runStore.findRun(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到运行记录: " + runId));
        if (runRecord.status() != AgentRunStatus.WAITING_CHILD) {
            throw new IllegalStateException("当前运行并未等待 child: " + runRecord.status().getCode());
        }
        AgentState state = loadLatestState(runId);
        List<String> waitingChildRunIds = snapshotWaitingChildRunIds(state);
        if (expectedChildRunId != null && !expectedChildRunId.isBlank() && !waitingChildRunIds.contains(expectedChildRunId)) {
            throw new IllegalStateException("等待中的 child run 不匹配，期望: " + expectedChildRunId + "，实际: " + waitingChildRunIds);
        }
        state.clearResumeCommand();
        state.beginResumeReplay();
        return state;
    }

    private AgentState loadLatestState(String runId) {
        AgentCheckpoint checkpoint = this.checkpointStore.findLatest(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到 checkpoint: " + runId));
        AgentStateSnapshot snapshot = this.jsonOperations.fromJson(checkpoint.stateJson(), AgentStateSnapshot.class);
        return snapshot.toState();
    }

    private static List<String> snapshotWaitingChildRunIds(AgentState state) {
        if (state == null) {
            return List.of();
        }
        List<String> waitingChildRunIds = state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS);
        if (waitingChildRunIds == null || waitingChildRunIds.isEmpty()) {
            String waitingChildRunId = state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
            if (waitingChildRunId == null || waitingChildRunId.isBlank()) {
                return List.of();
            }
            return List.of(waitingChildRunId);
        }
        return List.copyOf(waitingChildRunIds);
    }
}
