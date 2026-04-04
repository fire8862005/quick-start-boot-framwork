package org.dw.ai.memory.pgvector;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.port.RunStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * PostgreSQL 版运行态存储。
 */
public class JdbcRunStore implements RunStore {

    private final JdbcTemplate jdbcTemplate;

    public JdbcRunStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void createRun(AgentRunRecord runRecord) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_run(run_id, workflow_id, owner_id, session_id, status, current_node_id, output_text, error_message, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                runRecord.runId(), runRecord.workflowId(), runRecord.ownerId(), runRecord.sessionId(), runRecord.status().getCode(),
                runRecord.currentNodeId(), runRecord.outputText(), runRecord.errorMessage(), runRecord.createdAt(), runRecord.updatedAt());
    }

    @Override
    public void updateRun(AgentRunRecord runRecord) {
        this.jdbcTemplate.update(
                "UPDATE agent_run SET status = ?, current_node_id = ?, output_text = ?, error_message = ?, updated_at = ? WHERE run_id = ?",
                runRecord.status().getCode(), runRecord.currentNodeId(), runRecord.outputText(), runRecord.errorMessage(),
                runRecord.updatedAt(), runRecord.runId());
    }

    @Override
    public void saveNodeExecution(AgentNodeExecutionRecord record) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_node_execution(execution_id, run_id, workflow_id, node_id, status, route_key, error_message, started_at, finished_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                record.executionId(), record.runId(), record.workflowId(), record.nodeId(), record.status().getCode(),
                record.routeKey(), record.errorMessage(), record.startedAt(), record.finishedAt());
    }

    @Override
    public void saveToolExecution(AgentToolExecutionRecord record) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_tool_execution(execution_id, run_id, node_id, tool_call_id, tool_name, arguments_json, success, result_json, error_message, started_at, finished_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                record.executionId(), record.runId(), record.nodeId(), record.toolCallId(), record.toolName(), record.argumentsJson(),
                record.success(), record.resultJson(), record.errorMessage(), record.startedAt(), record.finishedAt());
    }

    @Override
    public void saveInterrupt(AgentInterrupt interrupt) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_interrupt(interrupt_id, run_id, node_id, interrupt_type, reason, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                interrupt.interruptId(), interrupt.runId(), interrupt.nodeId(), interrupt.type().getCode(), interrupt.reason(),
                interrupt.createdAt());
    }

    @Override
    public Optional<AgentRunRecord> findRun(String runId) {
        return this.jdbcTemplate.query(
                        "SELECT run_id, workflow_id, owner_id, session_id, status, current_node_id, output_text, error_message, created_at, updated_at FROM agent_run WHERE run_id = ?",
                        new AgentRunRowMapper(), runId)
                .stream()
                .findFirst();
    }

    private static final class AgentRunRowMapper implements RowMapper<AgentRunRecord> {

        @Override
        public AgentRunRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new AgentRunRecord(
                    rs.getString("run_id"),
                    rs.getString("workflow_id"),
                    rs.getString("owner_id"),
                    rs.getString("session_id"),
                    AgentRunStatus.valueOf(rs.getString("status")),
                    rs.getString("current_node_id"),
                    rs.getString("output_text"),
                    rs.getString("error_message"),
                    rs.getTimestamp("created_at").toLocalDateTime(),
                    rs.getTimestamp("updated_at").toLocalDateTime());
        }
    }

}
