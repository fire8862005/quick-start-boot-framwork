package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class LiteflowCheckpointResumeRestartIntegrationTest {

    private static final AtomicInteger RESTART_PROMPT_EXECUTION_COUNT = new AtomicInteger();

    @Container
    static final PostgreSQLContainer<?> POSTGRESQL = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
            .withDatabaseName("quick_ai_restart_test")
            .withUsername("agent")
            .withPassword("agent");

    @BeforeAll
    static void beforeAll() {
        POSTGRESQL.start();
    }

    @AfterAll
    static void afterAll() {
        POSTGRESQL.stop();
    }

    @Test
    void shouldResumeAfterRestart() {
        RESTART_PROMPT_EXECUTION_COUNT.set(0);
        ConfigurableApplicationContext firstContext = startContext();
        AgentGateway firstGateway = firstContext.getBean(AgentGateway.class);

        AgentResponse started = firstGateway.start(new AgentRequest("restart-approval-test", "u9", "s9", "需要审批然后继续"));
        assertThat(started.status().getCode()).isEqualTo("WAITING_APPROVAL");
        assertThat(RESTART_PROMPT_EXECUTION_COUNT.get()).isEqualTo(1);
        String runId = started.runId();
        firstContext.close();

        ConfigurableApplicationContext secondContext = startContext();
        AgentGateway secondGateway = secondContext.getBean(AgentGateway.class);
        AgentResponse resumed = secondGateway.resume(runId, ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of()));

        assertThat(resumed.status().getCode()).isEqualTo("COMPLETED");
        assertThat(resumed.outputText()).contains("重启恢复成功");
        assertThat(RESTART_PROMPT_EXECUTION_COUNT.get()).isEqualTo(1);
        secondContext.close();
    }

    @Test
    void shouldHandleConcurrentBatchStartAndResumeAfterRestart() {
        RESTART_PROMPT_EXECUTION_COUNT.set(0);
        int batchSize = 6;
        ConfigurableApplicationContext firstContext = startContext();
        AgentGateway firstGateway = firstContext.getBean(AgentGateway.class);

        List<AgentResponse> startedResponses = executeConcurrently(batchSize, index ->
                firstGateway.start(new AgentRequest(
                        "restart-approval-test",
                        "batch-user-" + index,
                        "batch-session-" + index,
                        "并发恢复压测-" + index)));

        assertThat(startedResponses)
                .hasSize(batchSize)
                .allSatisfy(response -> assertThat(response.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL));
        assertThat(RESTART_PROMPT_EXECUTION_COUNT.get()).isEqualTo(batchSize);
        List<String> runIds = startedResponses.stream().map(AgentResponse::runId).toList();
        firstContext.close();

        ConfigurableApplicationContext secondContext = startContext();
        AgentGateway secondGateway = secondContext.getBean(AgentGateway.class);
        List<AgentResponse> resumedResponses = executeConcurrently(runIds.size(), index ->
                secondGateway.resume(runIds.get(index), ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of())));

        assertThat(resumedResponses)
                .hasSize(batchSize)
                .allSatisfy(response -> {
                    assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
                    assertThat(response.outputText()).contains("重启恢复成功");
                });
        assertThat(RESTART_PROMPT_EXECUTION_COUNT.get()).isEqualTo(batchSize);
        secondContext.close();
    }

    private ConfigurableApplicationContext startContext() {
        return new SpringApplicationBuilder(RestartTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties(
                        "spring.datasource.url=" + POSTGRESQL.getJdbcUrl(),
                        "spring.datasource.username=" + POSTGRESQL.getUsername(),
                        "spring.datasource.password=" + POSTGRESQL.getPassword(),
                        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2",
                        "quick.ai.jdbc.initialize-schema=true",
                        "liteflow.rule-source=classpath*:liteflow/restart-flow.el.xml",
                        "liteflow.print-banner=false",
                        "liteflow.print-execution-log=false")
                .run();
    }

    private List<AgentResponse> executeConcurrently(int taskCount,
                                                    ThrowingIntFunction<AgentResponse> action) {
        ExecutorService executorService = Executors.newFixedThreadPool(Math.min(taskCount, 6));
        try {
            List<Callable<AgentResponse>> tasks = java.util.stream.IntStream.range(0, taskCount)
                    .mapToObj(index -> (Callable<AgentResponse>) () -> action.apply(index))
                    .toList();
            return executorService.invokeAll(tasks).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        }
                        catch (Exception exception) {
                            throw new IllegalStateException("并发测试任务执行失败", exception);
                        }
                    })
                    .toList();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并发测试被中断", exception);
        }
        finally {
            executorService.shutdownNow();
            try {
                executorService.awaitTermination(10, TimeUnit.SECONDS);
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowCheckpointResumeRestartIntegrationTest.class)
    @Import({RestartApprovalPromptCmp.class, RestartTools.class})
    static class RestartTestApplication {

        @Bean
        RestartModelGateway modelGateway() {
            return new RestartModelGateway();
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        JdbcSchemaInitializer jdbcSchemaInitializer(JdbcTemplate jdbcTemplate) {
            JdbcSchemaInitializer initializer = new JdbcSchemaInitializer(jdbcTemplate);
            initializer.initialize();
            return initializer;
        }

        @Bean
        CheckpointStore checkpointStore(JdbcTemplate jdbcTemplate) {
            return new JdbcTestCheckpointStore(jdbcTemplate);
        }

        @Bean
        RunStore runStore(JdbcTemplate jdbcTemplate) {
            return new JdbcTestRunStore(jdbcTemplate);
        }
    }

    @LiteflowComponent("restartApprovalPromptCmp")
    static class RestartApprovalPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            RESTART_PROMPT_EXECUTION_COUNT.incrementAndGet();
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "审批通过后请调用 echoTool 并返回重启恢复成功。");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_TITLE, "重启恢复审批");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_MESSAGE, "请确认重启后继续执行。");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_APPROVED_TARGET, "agentToolLoopCmp");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_REJECTED_TARGET, "agentFinalizeCmp");
        }
    }

    static class RestartModelGateway implements ModelGateway, StreamingModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            boolean hasToolResult = request.messages().stream().anyMatch(message -> message.role().getCode().equals("TOOL"));
            if (!hasToolResult) {
                return new AgentModelChatResponse("", List.of(new AgentToolCallRequest("tc-2", "echoTool",
                        "{\"message\":\"重启恢复成功\"}")), null, null);
            }
            return new AgentModelChatResponse("重启恢复成功", List.of(), null, null);
        }

        @Override
        public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
            if (sink == null) {
                return;
            }
            try {
                AgentModelChatResponse response = chat(request);
                long seq = 1L;
                if (response != null && response.toolCalls() != null) {
                    for (AgentToolCallRequest toolCall : response.toolCalls()) {
                        if (toolCall == null) {
                            continue;
                        }
                        String toolCallId = toolCall.id();
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_STARTED,
                                ModelStreamPayloadType.TOOL_CALL_DELTA,
                                Map.of("toolCallId", toolCallId),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                                ModelStreamPayloadType.TOOL_CALL_DELTA,
                                Map.of("toolCallId", toolCallId, "toolName", toolCall.toolName()),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                                ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                                Map.of("toolCallId", toolCallId, "fragment", toolCall.argumentsJson()),
                                seq++));
                    }
                }
                if (response != null && response.text() != null && !response.text().isEmpty()) {
                    sink.onEvent(new ModelStreamEvent(
                            ModelStreamEventType.TEXT_DELTA,
                            ModelStreamPayloadType.TEXT_DELTA,
                            response.text(),
                            seq));
                }
                sink.onComplete();
            }
            catch (Throwable throwable) {
                sink.onError(throwable);
            }
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
        }
    }

    @Component
    static class RestartTools {

        @AgentTool(name = "echoTool", description = "回显输入内容")
        public EchoResult echo(EchoRequest request) {
            return new EchoResult("tool:" + request.message());
        }
    }

    record EchoRequest(@AgentToolParam(description = "消息内容") String message) {
    }

    record EchoResult(String value) {
    }

    static class JdbcSchemaInitializer {

        private final JdbcTemplate jdbcTemplate;

        JdbcSchemaInitializer(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        void initialize() {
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
        }

    }

    static class JdbcTestCheckpointStore implements CheckpointStore {

        private final JdbcTemplate jdbcTemplate;

        JdbcTestCheckpointStore(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public void save(AgentCheckpoint checkpoint) {
            this.jdbcTemplate.update(
                    "INSERT INTO agent_checkpoint(checkpoint_id, run_id, workflow_id, node_id, sequence, state_json, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    checkpoint.checkpointId(), checkpoint.runId(), checkpoint.workflowId(), checkpoint.nodeId(),
                    checkpoint.sequence(), checkpoint.stateJson(), checkpoint.createdAt());
        }

        @Override
        public java.util.Optional<AgentCheckpoint> findLatest(String runId) {
            return this.jdbcTemplate.query(
                            "SELECT checkpoint_id, run_id, workflow_id, node_id, sequence, state_json, created_at FROM agent_checkpoint WHERE run_id = ? ORDER BY sequence DESC LIMIT 1",
                            checkpointRowMapper(), runId)
                    .stream()
                    .findFirst();
        }
    }

    static class JdbcTestRunStore implements RunStore {

        private final JdbcTemplate jdbcTemplate;

        JdbcTestRunStore(JdbcTemplate jdbcTemplate) {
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
                    interrupt.interruptId(), interrupt.runId(), interrupt.nodeId(), interrupt.type().getCode(),
                    interrupt.reason(), interrupt.createdAt());
        }

        @Override
        public java.util.Optional<AgentRunRecord> findRun(String runId) {
            return this.jdbcTemplate.query(
                            "SELECT run_id, workflow_id, owner_id, session_id, status, current_node_id, output_text, error_message, created_at, updated_at FROM agent_run WHERE run_id = ?",
                            runRowMapper(), runId)
                    .stream()
                    .findFirst();
        }

        @Override
        public void saveRunRelation(AgentRunRelationRecord relationRecord) {
            this.jdbcTemplate.update(
                    "INSERT INTO agent_run_relation(child_run_id, parent_run_id, root_run_id, parent_agent_id, child_agent_id, dispatch_node_id, dispatch_type, route_key, specialist_kind, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    relationRecord.childRunId(),
                    relationRecord.parentRunId(),
                    relationRecord.rootRunId(),
                    relationRecord.parentAgentId(),
                    relationRecord.childAgentId(),
                    relationRecord.dispatchNodeId(),
                    relationRecord.dispatchType(),
                    relationRecord.routeKey(),
                    relationRecord.specialistKind(),
                    relationRecord.createdAt());
        }

        @Override
        public java.util.Optional<AgentRunRelationRecord> findRunRelation(String runId) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.List<AgentRunRelationRecord> findChildRunRelations(String parentRunId) {
            return java.util.List.of();
        }
    }

    private static RowMapper<AgentCheckpoint> checkpointRowMapper() {
        return (rs, rowNum) -> new AgentCheckpoint(
                rs.getString("checkpoint_id"),
                rs.getString("run_id"),
                rs.getString("workflow_id"),
                rs.getString("node_id"),
                rs.getLong("sequence"),
                rs.getString("state_json"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }

    private static RowMapper<AgentRunRecord> runRowMapper() {
        return (rs, rowNum) -> new AgentRunRecord(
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

    @FunctionalInterface
    interface ThrowingIntFunction<T> {

        T apply(int index) throws Exception;
    }

}
