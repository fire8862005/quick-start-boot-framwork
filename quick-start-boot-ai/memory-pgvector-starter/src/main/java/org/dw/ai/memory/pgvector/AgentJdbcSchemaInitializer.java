package org.dw.ai.memory.pgvector;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 初始化 AI 骨架运行态表结构。
 */
public class AgentJdbcSchemaInitializer {

    private final JdbcTemplate jdbcTemplate;

    private final QuickAiJdbcProperties properties;

    public AgentJdbcSchemaInitializer(DataSource dataSource, QuickAiJdbcProperties properties) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.properties = properties;
    }

    public void initialize() {
        if (!this.properties.isInitializeSchema()) {
            return;
        }
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_run (" +
                "run_id VARCHAR(64) PRIMARY KEY," +
                "workflow_id VARCHAR(128) NOT NULL," +
                "owner_id VARCHAR(128)," +
                "session_id VARCHAR(128)," +
                "status VARCHAR(32) NOT NULL," +
                "current_node_id VARCHAR(128)," +
                "output_text TEXT," +
                "error_message TEXT," +
                "created_at TIMESTAMP NOT NULL," +
                "updated_at TIMESTAMP NOT NULL" +
                ")");
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_node_execution (" +
                "execution_id VARCHAR(64) PRIMARY KEY," +
                "run_id VARCHAR(64) NOT NULL," +
                "workflow_id VARCHAR(128) NOT NULL," +
                "node_id VARCHAR(128) NOT NULL," +
                "status VARCHAR(32) NOT NULL," +
                "route_key VARCHAR(128)," +
                "error_message TEXT," +
                "started_at TIMESTAMP NOT NULL," +
                "finished_at TIMESTAMP" +
                ")");
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_checkpoint (" +
                "checkpoint_id VARCHAR(64) PRIMARY KEY," +
                "run_id VARCHAR(64) NOT NULL," +
                "workflow_id VARCHAR(128) NOT NULL," +
                "node_id VARCHAR(128)," +
                "sequence BIGINT NOT NULL," +
                "state_json TEXT NOT NULL," +
                "created_at TIMESTAMP NOT NULL" +
                ")");
        this.jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_agent_checkpoint_run_sequence ON agent_checkpoint(run_id, sequence DESC)");
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_interrupt (" +
                "interrupt_id VARCHAR(64) PRIMARY KEY," +
                "run_id VARCHAR(64) NOT NULL," +
                "node_id VARCHAR(128)," +
                "interrupt_type VARCHAR(32) NOT NULL," +
                "reason TEXT," +
                "created_at TIMESTAMP NOT NULL" +
                ")");
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_tool_execution (" +
                "execution_id VARCHAR(64) PRIMARY KEY," +
                "run_id VARCHAR(64) NOT NULL," +
                "node_id VARCHAR(128)," +
                "tool_call_id VARCHAR(64)," +
                "tool_name VARCHAR(128) NOT NULL," +
                "arguments_json TEXT," +
                "success BOOLEAN NOT NULL," +
                "result_json TEXT," +
                "error_message TEXT," +
                "started_at TIMESTAMP NOT NULL," +
                "finished_at TIMESTAMP" +
                ")");
        this.jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS agent_run_relation (" +
                "child_run_id VARCHAR(64) PRIMARY KEY," +
                "parent_run_id VARCHAR(64) NOT NULL," +
                "root_run_id VARCHAR(64) NOT NULL," +
                "parent_agent_id VARCHAR(128)," +
                "child_agent_id VARCHAR(128)," +
                "dispatch_node_id VARCHAR(128)," +
                "dispatch_type VARCHAR(64)," +
                "route_key VARCHAR(128)," +
                "specialist_kind VARCHAR(64)," +
                "dispatch_group_id VARCHAR(128)," +
                "created_at TIMESTAMP NOT NULL" +
                ")");
        this.jdbcTemplate.execute("ALTER TABLE agent_run_relation ADD COLUMN IF NOT EXISTS dispatch_group_id VARCHAR(128)");
        this.jdbcTemplate.execute(
                "CREATE INDEX IF NOT EXISTS idx_agent_run_relation_parent_created ON agent_run_relation(parent_run_id, created_at DESC)");
    }

}
