package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证工具审批发生在 tool loop 内部时，重复批量运行与并发恢复仍然稳定。
 */
@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/tool-approval-resume-flow.el.xml",
        "liteflow.print-banner=false",
        "liteflow.print-execution-log=false",
        "spring.main.web-application-type=none",
        "quick.ai.approval.web.enabled=false",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration"
})
class LiteflowToolApprovalResumeIntegrationTest {

    private static final AtomicInteger TOOL_APPROVAL_PROMPT_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger TOOL_APPROVAL_MODEL_CALL_COUNT = new AtomicInteger();

    private static final AtomicInteger TOOL_APPROVAL_TOOL_EXECUTION_COUNT = new AtomicInteger();

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private CountingApprovalGateway approvalGateway;

    @BeforeEach
    void resetCounters() {
        TOOL_APPROVAL_PROMPT_EXECUTION_COUNT.set(0);
        TOOL_APPROVAL_MODEL_CALL_COUNT.set(0);
        TOOL_APPROVAL_TOOL_EXECUTION_COUNT.set(0);
        this.approvalGateway.reset();
    }

    @Test
    void shouldKeepToolApprovalResumeStableAcrossRepeatedConcurrentBatches() {
        int batchSize = 4;
        int rounds = 2;

        for (int round = 0; round < rounds; round++) {
            int currentRound = round;
            List<AgentResponse> startedResponses = executeConcurrently(batchSize, index ->
                    this.agentGateway.start(new AgentRequest(
                            "tool-approval-resume-test",
                            "tool-user-" + currentRound + "-" + index,
                            "tool-session-" + currentRound + "-" + index,
                            "请走工具审批-" + currentRound + "-" + index)));

            assertThat(startedResponses)
                    .hasSize(batchSize)
                    .allSatisfy(response -> {
                        assertThat(response.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
                        assertThat(response.approvalRequest()).isNotNull();
                    });
            assertThat(TOOL_APPROVAL_PROMPT_EXECUTION_COUNT.get()).isEqualTo(batchSize * (round + 1));
            assertThat(this.approvalGateway.submittedCount()).isEqualTo(batchSize * (round + 1));
            assertThat(TOOL_APPROVAL_TOOL_EXECUTION_COUNT.get()).isEqualTo(batchSize * round);

            List<String> runIds = startedResponses.stream().map(AgentResponse::runId).toList();
            List<AgentResponse> resumedResponses = executeConcurrently(runIds.size(), index ->
                    this.agentGateway.resume(runIds.get(index), ResumeCommand.approval(ApprovalDecision.APPROVED,
                            Map.of("source", "tool-batch"))));

            assertThat(resumedResponses)
                    .hasSize(batchSize)
                    .allSatisfy(response -> {
                        assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
                        assertThat(response.outputText()).isEqualTo("tool-approval-resume-ok");
                    });
            assertThat(TOOL_APPROVAL_TOOL_EXECUTION_COUNT.get()).isEqualTo(batchSize * (round + 1));
            assertThat(TOOL_APPROVAL_MODEL_CALL_COUNT.get()).isEqualTo(batchSize * (round + 1) * 2);
        }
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
                            throw new IllegalStateException("工具审批恢复并发测试任务执行失败", exception);
                        }
                    })
                    .toList();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("工具审批恢复并发测试被中断", exception);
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

    @SpringBootApplication(scanBasePackageClasses = LiteflowToolApprovalResumeIntegrationTest.class)
    @Import({ToolApprovalPromptCmp.class, ApprovalTools.class})
    static class TestApplication {

        @Bean
        ToolApprovalModelGateway modelGateway() {
            return new ToolApprovalModelGateway();
        }

        @Bean
        CountingApprovalGateway countingApprovalGateway() {
            return new CountingApprovalGateway();
        }

        @Bean
        ApprovalGateway approvalGateway(CountingApprovalGateway countingApprovalGateway) {
            return countingApprovalGateway;
        }
    }

    @LiteflowComponent("toolApprovalPromptCmp")
    static class ToolApprovalPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            TOOL_APPROVAL_PROMPT_EXECUTION_COUNT.incrementAndGet();
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT,
                    "请调用 approvalEchoTool 并在拿到工具结果后给出最终回答。");
        }
    }

    static class ToolApprovalModelGateway implements ModelGateway, StreamingModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            TOOL_APPROVAL_MODEL_CALL_COUNT.incrementAndGet();
            boolean hasToolResult = request.messages().stream()
                    .anyMatch(message -> message.role() == AgentMessageRole.TOOL);
            if (!hasToolResult) {
                return new AgentModelChatResponse("", List.of(new AgentToolCallRequest(
                        "approval-tool-call",
                        "approvalEchoTool",
                        "{\"message\":\"tool approved\"}")), null, null);
            }
            return new AgentModelChatResponse("tool-approval-resume-ok", List.of(), null, null);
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
    static class ApprovalTools {

        @AgentTool(name = "approvalEchoTool", description = "需要审批后才能执行的回显工具",
                approvalMode = AgentToolApprovalMode.REQUIRED)
        public ToolEchoResult run(ToolEchoRequest request) {
            TOOL_APPROVAL_TOOL_EXECUTION_COUNT.incrementAndGet();
            return new ToolEchoResult("tool:" + request.message());
        }
    }

    record ToolEchoRequest(@AgentToolParam(description = "工具消息") String message) {
    }

    record ToolEchoResult(String value) {
    }

    static class CountingApprovalGateway implements ApprovalGateway {

        private final AtomicInteger submittedCount = new AtomicInteger();

        @Override
        public void submit(ApprovalRequest request) {
            this.submittedCount.incrementAndGet();
        }

        @Override
        public ResumeCommand toResumeCommand(String runId, ResumeCommand decision) {
            return decision;
        }

        int submittedCount() {
            return this.submittedCount.get();
        }

        void reset() {
            this.submittedCount.set(0);
        }
    }

    @FunctionalInterface
    interface ThrowingIntFunction<T> {

        T apply(int index) throws Exception;
    }

}
