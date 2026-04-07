package org.dw.ai.orchestration.liteflow;

import java.util.Map;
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
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ModelGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.yomahub.liteflow.annotation.LiteflowComponent;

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

    private static final AtomicInteger PARALLEL_STABLE_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger PARALLEL_RESUMED_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger SUBCHAIN_PREPARE_EXECUTION_COUNT = new AtomicInteger();

    private static final AtomicInteger SUBCHAIN_RESUMED_EXECUTION_COUNT = new AtomicInteger();

    @Autowired
    private AgentGateway agentGateway;

    @BeforeEach
    void resetCounters() {
        PARALLEL_STABLE_EXECUTION_COUNT.set(0);
        PARALLEL_RESUMED_EXECUTION_COUNT.set(0);
        SUBCHAIN_PREPARE_EXECUTION_COUNT.set(0);
        SUBCHAIN_RESUMED_EXECUTION_COUNT.set(0);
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

    @SpringBootApplication(scanBasePackageClasses = LiteflowAdvancedResumeIntegrationTest.class)
    @Import({ResumeWhenStableCmp.class, ResumeWhenInterruptCmp.class, ResumeSubPrepareCmp.class, ResumeSubInterruptCmp.class})
    static class TestApplication {

        @Bean
        ModelGateway modelGateway() {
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
            flowContext.getState().setResumeCommand(null);
            flowContext.getState().setOutputText("parallel-resume-ok");
            flowContext.getState().getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT, "parallel-resume-ok"));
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
            flowContext.getState().setResumeCommand(null);
            flowContext.getState().setOutputText("subchain-resume-ok");
            flowContext.getState().getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT, "subchain-resume-ok"));
        }
    }

    static class NoopModelGateway implements ModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            return new AgentModelChatResponse("", java.util.List.of(), null, null);
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
        }
    }

}
