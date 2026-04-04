package org.dw.ai.core.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.port.CheckpointStore;

/**
 * 内存版 checkpoint 存储，主要用于单测与最小运行态。
 */
public class InMemoryCheckpointStore implements CheckpointStore {

    private final Map<String, AgentCheckpoint> latestCheckpointByRunId = new ConcurrentHashMap<>();

    @Override
    public void save(AgentCheckpoint checkpoint) {
        this.latestCheckpointByRunId.put(checkpoint.runId(), checkpoint);
    }

    @Override
    public Optional<AgentCheckpoint> findLatest(String runId) {
        return Optional.ofNullable(this.latestCheckpointByRunId.get(runId));
    }

}
