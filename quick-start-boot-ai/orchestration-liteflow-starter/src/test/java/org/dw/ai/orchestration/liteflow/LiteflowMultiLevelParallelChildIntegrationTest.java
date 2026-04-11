package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Phase B 的多层并行 child 场景测试，锁定 child 层 fan-out 的等待与失败传播行为。
 */
@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/multi-level-parallel-child-phase-b-flow.el.xml",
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
class LiteflowMultiLevelParallelChildIntegrationTest {

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void shouldFailParentWhenAnyGrandchildFails() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("multi-level-parallel-child-phase-b-one-failed-main", "u1", "s1", "phase-b one failed"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunIds()).hasSize(1);

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        AgentRunView childRun = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-one-failed-child".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();

        assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(childRun.waitingChildRunIds()).hasSize(2);

        AgentRunView successGrandchild = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-grandchild-success-1".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();
        AgentRunView failingGrandchild = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-grandchild-failure".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();

        assertThat(successGrandchild.status()).isEqualTo(AgentRunStatus.INTERRUPTED);
        assertThat(failingGrandchild.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

        AgentResponse firstGrandchild = this.agentGateway.resume(
                successGrandchild.runId(),
                ResumeCommand.manual(Map.of("source", "grandchild-success-1")));
        assertThat(firstGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childAfterFirstGrandchild = this.agentGateway.getRun(childRun.runId());
        assertThat(childAfterFirstGrandchild.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(childAfterFirstGrandchild.waitingChildRunIds())
                .containsExactlyInAnyOrder(successGrandchild.runId(), failingGrandchild.runId());

        AgentResponse secondGrandchild = this.agentGateway.resume(
                failingGrandchild.runId(),
                ResumeCommand.manual(Map.of("source", "grandchild-failure")));
        assertThat(secondGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView parentFailed = this.agentGateway.getRun(started.runId());
        assertThat(parentFailed.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(parentFailed.errorMessage()).contains("phase-b-grandchild-failure");

        AgentRunView childFailed = this.agentGateway.getRun(childRun.runId());
        assertThat(childFailed.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunTreeView failedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(failedTree.runs())
                .extracting(AgentRunView::workflowId, AgentRunView::status)
                .containsExactlyInAnyOrder(
                        tuple(childRun.workflowId(), AgentRunStatus.FAILED),
                        tuple(successGrandchild.workflowId(), AgentRunStatus.COMPLETED),
                        tuple(failingGrandchild.workflowId(), AgentRunStatus.FAILED));
    }

    @Test
    void shouldCompleteParentAfterAllGrandchildrenResume() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("multi-level-parallel-child-phase-b-all-success-main", "u1", "s1", "phase-b all success"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunIds()).hasSize(1);

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        AgentRunView childRun = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-all-success-child".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();

        assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(childRun.waitingChildRunIds()).hasSize(2);

        AgentRunView firstGrandchild = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-grandchild-success-1".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();
        AgentRunView secondGrandchild = startedTree.runs().stream()
                .filter(run -> "multi-level-parallel-child-phase-b-grandchild-success-2".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();

        AgentResponse firstResume = this.agentGateway.resume(
                firstGrandchild.runId(),
                ResumeCommand.manual(Map.of("source", "grandchild-success-1")));
        assertThat(firstResume.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childAfterFirstGrandchild = this.agentGateway.getRun(childRun.runId());
        assertThat(childAfterFirstGrandchild.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(childAfterFirstGrandchild.waitingChildRunIds())
                .containsExactlyInAnyOrder(firstGrandchild.runId(), secondGrandchild.runId());

        AgentResponse secondResume = this.agentGateway.resume(
                secondGrandchild.runId(),
                ResumeCommand.manual(Map.of("source", "grandchild-success-2")));
        assertThat(secondResume.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childCompleted = this.agentGateway.getRun(childRun.runId());
        assertThat(childCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(childCompleted.outputText()).isEqualTo("child-after-parallel-grandchildren");

        AgentRunView parentCompleted = this.agentGateway.getRun(started.runId());
        assertThat(parentCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parentCompleted.outputText()).isEqualTo("parent-after-child-after-parallel-grandchildren");
        assertThat(parentCompleted.waitingChildRunIds()).isEmpty();

        AgentRunTreeView completedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(completedTree.runs())
                .extracting(AgentRunView::workflowId, AgentRunView::status)
                .containsExactlyInAnyOrder(
                        tuple(childRun.workflowId(), AgentRunStatus.COMPLETED),
                        tuple(firstGrandchild.workflowId(), AgentRunStatus.COMPLETED),
                        tuple(secondGrandchild.workflowId(), AgentRunStatus.COMPLETED));
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowMultiLevelParallelChildIntegrationTest.class)
    @Import({
            PhaseBParentDispatchAllSuccessCmp.class,
            PhaseBParentDispatchOneFailedCmp.class,
            PhaseBParentAfterCmp.class,
            PhaseBChildDispatchAllSuccessCmp.class,
            PhaseBChildDispatchOneFailedCmp.class,
            PhaseBChildAfterCmp.class,
            PhaseBGrandchildManualInterruptCmp.class,
            PhaseBGrandchildSuccessReplyACmp.class,
            PhaseBGrandchildSuccessReplyBCmp.class,
            PhaseBGrandchildFailureCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    /**
     * 根节点在 all-success 流中派发 child，并保持 root WAITING_CHILD 直到 child 返回。
     */
    @LiteflowComponent("phaseBParentDispatchAllSuccessCmp")
    static class PhaseBParentDispatchAllSuccessCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-all-success-child", "child", "worker"));
        }
    }

    /**
     * 根节点在 one-failed 流中派发 child（child 会再 fan-out 出一个失败的 grandchild）。
     */
    @LiteflowComponent("phaseBParentDispatchOneFailedCmp")
    static class PhaseBParentDispatchOneFailedCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-one-failed-child", "child", "worker"));
        }
    }

    /**
     * 根节点在 child 完成后填充最终输出。
     */
    @LiteflowComponent("phaseBParentAfterCmp")
    static class PhaseBParentAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("parent-after-child-after-parallel-grandchildren");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "parent-after-child-after-parallel-grandchildren"));
        }
    }

    /**
     * child 负责把两个 grandchild 并发派发出去，并使用等待组通道控制一次循环。
     */
    @LiteflowComponent("phaseBChildDispatchAllSuccessCmp")
    static class PhaseBChildDispatchAllSuccessCmp extends LiteflowParallelChildIntegrationTest.AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "phase-b-grandchild-success-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-grandchild-success-1", "grandchild-1",
                            "specialist"),
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-grandchild-success-2", "grandchild-2",
                            "specialist"));
        }
    }

    /**
     * child 在 one-failed 路径中派发一对 grandchild，其中一个最终失败。
     */
    @LiteflowComponent("phaseBChildDispatchOneFailedCmp")
    static class PhaseBChildDispatchOneFailedCmp extends LiteflowParallelChildIntegrationTest.AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "phase-b-grandchild-failure-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-grandchild-success-1", "grandchild-1",
                            "specialist"),
                    new AgentChildExecutionRequest("multi-level-parallel-child-phase-b-grandchild-failure",
                            "grandchild-failure", "specialist"));
        }
    }

    /**
     * child 派发完 grandchild 后的收尾逻辑。
     */
    @LiteflowComponent("phaseBChildAfterCmp")
    static class PhaseBChildAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("child-after-parallel-grandchildren");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "child-after-parallel-grandchildren"));
        }
    }

    /**
     * 所有 grandchild 进入手工 resume，保证 child 只在确认孩子 completes 后继续。
     */
    @LiteflowComponent("phaseBGrandchildManualInterruptCmp")
    static class PhaseBGrandchildManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "grandchild manual resume required", null);
            }
        }
    }

    /**
     * 成功分支的第一个 grandchild 回复逻辑。
     */
    @LiteflowComponent("phaseBGrandchildSuccessReplyACmp")
    static class PhaseBGrandchildSuccessReplyACmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("grandchild-success-1-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "grandchild-success-1-resumed"));
        }
    }

    /**
     * 成功分支的第二个 grandchild 回复逻辑。
     */
    @LiteflowComponent("phaseBGrandchildSuccessReplyBCmp")
    static class PhaseBGrandchildSuccessReplyBCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("grandchild-success-2-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "grandchild-success-2-resumed"));
        }
    }

    /**
     * one-failed 场景的 grandchild，在 resume 后直接抛异常让 child 失败。
     */
    @LiteflowComponent("phaseBGrandchildFailureCmp")
    static class PhaseBGrandchildFailureCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "grandchild manual resume required", null);
            }
            flowContext.getState().clearResumeCommand();
            throw new IllegalStateException("phase-b-grandchild-failure");
        }
    }

    static class NoopModelGateway implements ModelGateway, StreamingModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            return new AgentModelChatResponse("", List.of(), null, null);
        }

        @Override
        public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
            if (sink != null) {
                sink.onComplete();
            }
        }

        @Override
        public float[] embed(String text) {
            return new float[]{1.0f};
        }
    }
}
