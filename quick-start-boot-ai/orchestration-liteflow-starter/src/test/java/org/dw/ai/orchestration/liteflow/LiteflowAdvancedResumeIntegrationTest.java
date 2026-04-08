package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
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

import com.yomahub.liteflow.annotation.LiteflowComponent;
import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证并行节点和子链路在恢复时不会重复执行已成功节点。
 */
@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/resume-advanced-flow.el.xml",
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
class LiteflowAdvancedResumeIntegrationTest {

    private static final AttributeKey<Integer> REUSED_MULTI_EXECUTION_COUNT_KEY =
            AttributeKey.valueOf("test.reusedMultiExecutionCount", Integer.class);

    private static final AtomicInteger PARALLEL_STABLE_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger PARALLEL_RESUMED_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger SUBCHAIN_PREPARE_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger SUBCHAIN_RESUMED_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger REUSED_NODE_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger REUSED_MULTI_NODE_EXECUTION_COUNT = new AtomicInteger();

    @Autowired
    private AgentGateway agentGateway;

    @BeforeEach
    void resetCounters() {
        PARALLEL_STABLE_EXECUTION_COUNT.set(0);
        PARALLEL_RESUMED_EXECUTION_COUNT.set(0);
        SUBCHAIN_PREPARE_EXECUTION_COUNT.set(0);
        SUBCHAIN_RESUMED_EXECUTION_COUNT.set(0);
        REUSED_NODE_EXECUTION_COUNT.set(0);
        REUSED_MULTI_NODE_EXECUTION_COUNT.set(0);
    }

    @Test
    void shouldSkipCompletedParallelBranchDuringResume() {
        AgentResponse started = this.agentGateway.start(new AgentRequest("parallel-resume-test", "u1", "s1", "parallel"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.INTERRUPTED);
        assertThat(PARALLEL_STABLE_EXECUTION_COUNT.get()).isEqualTo(1);

        AgentResponse resumed = this.agentGateway.resume(started.runId(), ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(resumed.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumed.outputText()).isEqualTo("parallel-resume-ok");
        assertThat(PARALLEL_STABLE_EXECUTION_COUNT.get()).isEqualTo(1);
        assertThat(PARALLEL_RESUMED_EXECUTION_COUNT.get()).isEqualTo(1);
    }

    @Test
    void shouldSkipCompletedSubchainNodesDuringResume() {
        AgentResponse started = this.agentGateway.start(new AgentRequest("subchain-resume-test", "u2", "s2", "subchain"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.INTERRUPTED);
        assertThat(SUBCHAIN_PREPARE_EXECUTION_COUNT.get()).isEqualTo(1);

        AgentResponse resumed = this.agentGateway.resume(started.runId(), ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(resumed.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumed.outputText()).isEqualTo("subchain-resume-ok");
        assertThat(SUBCHAIN_PREPARE_EXECUTION_COUNT.get()).isEqualTo(1);
        assertThat(SUBCHAIN_RESUMED_EXECUTION_COUNT.get()).isEqualTo(1);
    }

    @Test
    void shouldReplayRepeatedNodeOnlyForUnfinishedOccurrence() {
        AgentResponse started = this.agentGateway.start(new AgentRequest("reused-node-resume-test", "u3", "s3", "reused"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.INTERRUPTED);
        assertThat(REUSED_NODE_EXECUTION_COUNT.get()).isEqualTo(1);

        AgentResponse resumed = this.agentGateway.resume(started.runId(), ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(resumed.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumed.outputText()).isEqualTo("reused-node-resume-ok");
        assertThat(REUSED_NODE_EXECUTION_COUNT.get()).isEqualTo(2);
    }

    @Test
    void shouldKeepParallelResumeStableAcrossRepeatedConcurrentBatches() {
        int batchSize = 4;
        int rounds = 2;

        for (int round = 0; round < rounds; round++) {
            int currentRound = round;
            List<AgentResponse> startedResponses = executeConcurrently(batchSize, index ->
                    this.agentGateway.start(new AgentRequest(
                            "parallel-resume-test",
                            "parallel-user-" + currentRound + "-" + index,
                            "parallel-session-" + currentRound + "-" + index,
                            "parallel-batch-" + currentRound + "-" + index)));

            assertThat(startedResponses)
                    .hasSize(batchSize)
                    .allSatisfy(response -> assertThat(response.status()).isEqualTo(AgentRunStatus.INTERRUPTED));

            List<String> runIds = startedResponses.stream().map(AgentResponse::runId).toList();
            List<AgentResponse> resumedResponses = executeConcurrently(runIds.size(), index ->
                    this.agentGateway.resume(runIds.get(index), ResumeCommand.manual(Map.of("source", "batch"))));

            assertThat(resumedResponses)
                    .hasSize(batchSize)
                    .allSatisfy(response -> {
                        assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
                        assertThat(response.outputText()).isEqualTo("parallel-resume-ok");
                    });
        }

        assertThat(PARALLEL_STABLE_EXECUTION_COUNT.get()).isEqualTo(batchSize * rounds);
        assertThat(PARALLEL_RESUMED_EXECUTION_COUNT.get()).isEqualTo(batchSize * rounds);
    }

    @Test
    void shouldHandleConcurrentRepeatedNodeMultiResumeBatches() {
        int batchSize = 4;

        List<AgentResponse> startedResponses = executeConcurrently(batchSize, index ->
                this.agentGateway.start(new AgentRequest(
                        "reused-node-multi-resume-test",
                        "reused-user-" + index,
                        "reused-session-" + index,
                        "reused-batch-" + index)));

        assertThat(startedResponses)
                .hasSize(batchSize)
                .allSatisfy(response -> assertThat(response.status()).isEqualTo(AgentRunStatus.INTERRUPTED));
        assertThat(REUSED_MULTI_NODE_EXECUTION_COUNT.get()).isEqualTo(batchSize);

        List<String> runIds = startedResponses.stream().map(AgentResponse::runId).toList();
        List<AgentResponse> firstResumedResponses = executeConcurrently(runIds.size(), index ->
                this.agentGateway.resume(runIds.get(index), ResumeCommand.manual(Map.of("stage", "round1"))));

        assertThat(firstResumedResponses)
                .hasSize(batchSize)
                .allSatisfy(response -> assertThat(response.status()).isEqualTo(AgentRunStatus.INTERRUPTED));
        assertThat(REUSED_MULTI_NODE_EXECUTION_COUNT.get()).isEqualTo(batchSize * 2);

        List<AgentResponse> secondResumedResponses = executeConcurrently(runIds.size(), index ->
                this.agentGateway.resume(runIds.get(index), ResumeCommand.manual(Map.of("stage", "round2"))));

        assertThat(secondResumedResponses)
                .hasSize(batchSize)
                .allSatisfy(response -> {
                    assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
                    assertThat(response.outputText()).isEqualTo("reused-node-multi-resume-ok");
                });
        assertThat(REUSED_MULTI_NODE_EXECUTION_COUNT.get()).isEqualTo(batchSize * 3);
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowAdvancedResumeIntegrationTest.class)
    @Import({
            ResumeWhenStableCmp.class,
            ResumeWhenInterruptCmp.class,
            ResumeSubPrepareCmp.class,
            ResumeSubInterruptCmp.class,
            ReusedResumeCmp.class,
            ReusedResumeGateCmp.class,
            ReusedMultiResumeCmp.class,
            ReusedMultiResumeGateCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("resumeWhenStableCmp")
    static class ResumeWhenStableCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            PARALLEL_STABLE_EXECUTION_COUNT.incrementAndGet();
        }
    }

    @LiteflowComponent("resumeWhenInterruptCmp")
    static class ResumeWhenInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) throws Exception {
            if (flowContext.getState().getResumeCommand() == null) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                while (PARALLEL_STABLE_EXECUTION_COUNT.get() == 0 && System.nanoTime() < deadline) {
                    TimeUnit.MILLISECONDS.sleep(10);
                }
                throw new AgentInterruptException(InterruptType.MANUAL, "parallel resume required", null);
            }
            PARALLEL_RESUMED_EXECUTION_COUNT.incrementAndGet();
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("parallel-resume-ok");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "parallel-resume-ok"));
        }
    }

    @LiteflowComponent("resumeSubPrepareCmp")
    static class ResumeSubPrepareCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            SUBCHAIN_PREPARE_EXECUTION_COUNT.incrementAndGet();
        }
    }

    @LiteflowComponent("resumeSubInterruptCmp")
    static class ResumeSubInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "subchain resume required", null);
            }
            SUBCHAIN_RESUMED_EXECUTION_COUNT.incrementAndGet();
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("subchain-resume-ok");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "subchain-resume-ok"));
        }
    }

    @LiteflowComponent("reusedResumeCmp")
    static class ReusedResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            int currentCount = REUSED_NODE_EXECUTION_COUNT.incrementAndGet();
            if (currentCount >= 2) {
                flowContext.getState().updateOutputText("reused-node-resume-ok");
                flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                        "reused-node-resume-ok"));
            }
        }
    }

    @LiteflowComponent("reusedResumeGateCmp")
    static class ReusedResumeGateCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "reused node resume required", null);
            }
            flowContext.getState().clearResumeCommand();
        }
    }

    @LiteflowComponent("reusedMultiResumeCmp")
    static class ReusedMultiResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            REUSED_MULTI_NODE_EXECUTION_COUNT.incrementAndGet();
            Integer currentCount = flowContext.getState().getAttribute(REUSED_MULTI_EXECUTION_COUNT_KEY);
            int nextCount = currentCount == null ? 1 : currentCount + 1;
            flowContext.getState().putAttribute(REUSED_MULTI_EXECUTION_COUNT_KEY, nextCount);
            if (nextCount >= 3) {
                flowContext.getState().updateOutputText("reused-node-multi-resume-ok");
                flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                        "reused-node-multi-resume-ok"));
            }
        }
    }

    @LiteflowComponent("reusedMultiResumeGateCmp")
    static class ReusedMultiResumeGateCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "reused multi resume required", null);
            }
            flowContext.getState().clearResumeCommand();
        }
    }

    static class NoopModelGateway implements ModelGateway, StreamingModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            return new AgentModelChatResponse("", java.util.List.of(), null, null);
        }

        @Override
        public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
            if (sink == null) {
                return;
            }
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    "",
                    1L));
            sink.onComplete();
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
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
                            throw new IllegalStateException("并发恢复测试任务执行失败", exception);
                        }
                    })
                    .toList();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并发恢复测试被中断", exception);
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

    @FunctionalInterface
    interface ThrowingIntFunction<T> {

        T apply(int index) throws Exception;
    }

}
