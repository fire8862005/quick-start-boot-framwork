package org.dw.ai.memory.pgvector;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.port.CheckpointStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * PostgreSQL 版 checkpoint 存储。
 */
public class JdbcCheckpointStore implements CheckpointStore {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCheckpointStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void save(AgentCheckpoint checkpoint) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_checkpoint(checkpoint_id, run_id, workflow_id, node_id, sequence, state_json, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                checkpoint.checkpointId(), checkpoint.runId(), checkpoint.workflowId(), checkpoint.nodeId(), checkpoint.sequence(),
                checkpoint.stateJson(), checkpoint.createdAt());
    }

    @Override
    public Optional<AgentCheckpoint> findLatest(String runId) {
        return this.jdbcTemplate.query(
                        "SELECT checkpoint_id, run_id, workflow_id, node_id, sequence, state_json, created_at FROM agent_checkpoint WHERE run_id = ? ORDER BY sequence DESC LIMIT 1",
                        new AgentCheckpointRowMapper(), runId)
                .stream()
                .findFirst();
    }

    private static final class AgentCheckpointRowMapper implements RowMapper<AgentCheckpoint> {

        @Override
        public AgentCheckpoint mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new AgentCheckpoint(
                    rs.getString("checkpoint_id"),
                    rs.getString("run_id"),
                    rs.getString("workflow_id"),
                    rs.getString("node_id"),
                    rs.getLong("sequence"),
                    rs.getString("state_json"),
                    rs.getTimestamp("created_at").toLocalDateTime());
        }
    }

}
