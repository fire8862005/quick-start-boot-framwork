package org.dw.ai.api.port;

import java.util.Optional;

import org.dw.ai.api.model.AgentCheckpoint;

/**
 * 工作流快照存储端口。
 */
public interface CheckpointStore {

    /**
     * 保存一次 checkpoint。
     *
     * @param checkpoint 快照记录
     */
    void save(AgentCheckpoint checkpoint);

    /**
     * 读取最新 checkpoint。
     *
     * @param runId 运行 id
     * @return 最新快照
     */
    Optional<AgentCheckpoint> findLatest(String runId);

}
