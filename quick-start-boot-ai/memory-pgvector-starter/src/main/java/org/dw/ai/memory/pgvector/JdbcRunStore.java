package org.dw.ai.memory.pgvector;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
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

    @Override
    public void saveRunRelation(AgentRunRelationRecord relationRecord) {
        this.jdbcTemplate.update(
                "INSERT INTO agent_run_relation(child_run_id, parent_run_id, root_run_id, parent_agent_id, child_agent_id, dispatch_node_id, dispatch_type, route_key, specialist_kind, dispatch_group_id, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (child_run_id) DO UPDATE SET parent_run_id = EXCLUDED.parent_run_id, root_run_id = EXCLUDED.root_run_id, parent_agent_id = EXCLUDED.parent_agent_id, child_agent_id = EXCLUDED.child_agent_id, dispatch_node_id = EXCLUDED.dispatch_node_id, dispatch_type = EXCLUDED.dispatch_type, route_key = EXCLUDED.route_key, specialist_kind = EXCLUDED.specialist_kind, dispatch_group_id = EXCLUDED.dispatch_group_id, created_at = EXCLUDED.created_at",
                relationRecord.childRunId(),
                relationRecord.parentRunId(),
                relationRecord.rootRunId(),
                relationRecord.parentAgentId(),
                relationRecord.childAgentId(),
                relationRecord.dispatchNodeId(),
                relationRecord.dispatchType(),
                relationRecord.routeKey(),
                relationRecord.specialistKind(),
                relationRecord.dispatchGroupId(),
                relationRecord.createdAt());
    }

    @Override
    public Optional<AgentRunRelationRecord> findRunRelation(String runId) {
        return this.jdbcTemplate.query(
                        "SELECT child_run_id, parent_run_id, root_run_id, parent_agent_id, child_agent_id, dispatch_node_id, dispatch_type, route_key, specialist_kind, dispatch_group_id, created_at FROM agent_run_relation WHERE child_run_id = ?",
                        new AgentRunRelationRowMapper(), runId)
                .stream()
                .findFirst();
    }

    @Override
    public List<AgentRunRelationRecord> findChildRunRelations(String parentRunId) {
        return this.jdbcTemplate.query(
                "SELECT child_run_id, parent_run_id, root_run_id, parent_agent_id, child_agent_id, dispatch_node_id, dispatch_type, route_key, specialist_kind, dispatch_group_id, created_at FROM agent_run_relation WHERE parent_run_id = ? ORDER BY created_at ASC, child_run_id ASC",
                new AgentRunRelationRowMapper(), parentRunId);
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

    private static final class AgentRunRelationRowMapper implements RowMapper<AgentRunRelationRecord> {

        @Override
        public AgentRunRelationRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new AgentRunRelationRecord(
                    rs.getString("child_run_id"),
                    rs.getString("parent_run_id"),
                    rs.getString("root_run_id"),
                    rs.getString("parent_agent_id"),
                    rs.getString("child_agent_id"),
                    rs.getString("dispatch_node_id"),
                    rs.getString("dispatch_type"),
                    rs.getString("route_key"),
                    rs.getString("specialist_kind"),
                    rs.getString("dispatch_group_id"),
                    rs.getTimestamp("created_at").toLocalDateTime());
        }
    }

}
