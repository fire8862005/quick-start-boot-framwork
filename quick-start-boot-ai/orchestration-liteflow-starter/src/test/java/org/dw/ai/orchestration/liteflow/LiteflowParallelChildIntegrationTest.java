package org.dw.ai.orchestration.liteflow;

import java.util.ArrayList;
import java.util.List;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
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
import org.dw.ai.api.model.AgentState;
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

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/parallel-child-phase3-flow.el.xml",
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
class LiteflowParallelChildIntegrationTest {

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void shouldCompleteParentAfterAllParallelChildrenResume() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("parallel-child-success-main", "u1", "s1", "并行 child 全成功"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunIds()).hasSize(2);

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.runs()).hasSize(2);
        assertThat(startedTree.runs())
                .allSatisfy(child -> assertThat(child.status()).isEqualTo(AgentRunStatus.INTERRUPTED));

        String firstChildRunId = startedTree.runs().stream()
                .filter(child -> "parallel-child-success-worker-a".equals(child.workflowId()))
                .findFirst()
                .orElseThrow()
                .runId();
        String secondChildRunId = startedTree.runs().stream()
                .filter(child -> "parallel-child-success-worker-b".equals(child.workflowId()))
                .findFirst()
                .orElseThrow()
                .runId();

        AgentResponse firstChild = this.agentGateway.resume(
                firstChildRunId,
                ResumeCommand.manual(java.util.Map.of("source", "parallel-child-1")));
        assertThat(firstChild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView parentAfterFirstChild = this.agentGateway.getRun(started.runId());
        assertThat(parentAfterFirstChild.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(parentAfterFirstChild.waitingChildRunIds()).containsExactlyElementsOf(started.waitingChildRunIds());

        AgentResponse secondChild = this.agentGateway.resume(
                secondChildRunId,
                ResumeCommand.manual(java.util.Map.of("source", "parallel-child-2")));
        assertThat(secondChild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView parentCompleted = this.agentGateway.getRun(started.runId());
        assertThat(parentCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parentCompleted.outputText()).isEqualTo("parallel-parent-complete");
        assertThat(parentCompleted.waitingChildRunIds()).isEmpty();

        AgentRunTreeView completedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(completedTree.runs()).hasSize(2);
        assertThat(completedTree.runs())
                .allSatisfy(child -> assertThat(child.status()).isEqualTo(AgentRunStatus.COMPLETED));
    }

    @Test
    void shouldFailParentWhenAnyParallelChildFails() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("parallel-child-failure-main", "u1", "s1", "并行 child 单失败"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunIds()).hasSize(2);

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.runs()).hasSize(2);
        assertThat(startedTree.runs())
                .allSatisfy(child -> assertThat(child.status()).isEqualTo(AgentRunStatus.INTERRUPTED));

        String firstChildRunId = startedTree.runs().stream()
                .filter(child -> "parallel-child-failure-worker-a".equals(child.workflowId()))
                .findFirst()
                .orElseThrow()
                .runId();
        String secondChildRunId = startedTree.runs().stream()
                .filter(child -> "parallel-child-failure-worker-b".equals(child.workflowId()))
                .findFirst()
                .orElseThrow()
                .runId();

        AgentResponse firstChild = this.agentGateway.resume(
                firstChildRunId,
                ResumeCommand.manual(java.util.Map.of("source", "parallel-child-success")));
        assertThat(firstChild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView parentAfterFirstChild = this.agentGateway.getRun(started.runId());
        assertThat(parentAfterFirstChild.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        AgentResponse secondChild = this.agentGateway.resume(
                secondChildRunId,
                ResumeCommand.manual(java.util.Map.of("source", "parallel-child-fail")));
        assertThat(secondChild.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView parentFailed = this.agentGateway.getRun(started.runId());
        assertThat(parentFailed.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(parentFailed.errorMessage()).contains("parallel-child-b failed");

        AgentRunTreeView failedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(failedTree.runs()).hasSize(2);
        assertThat(failedTree.runs())
                .extracting(AgentRunView::status)
                .containsExactlyInAnyOrder(AgentRunStatus.COMPLETED, AgentRunStatus.FAILED);
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowParallelChildIntegrationTest.class)
    @Import({
            ParallelDispatchSuccessCmp.class,
            ParallelDispatchFailureCmp.class,
            ParallelParentContinueCmp.class,
            ParallelChildManualInterruptCmp.class,
            ParallelChildSuccessReplyACmp.class,
            ParallelChildSuccessReplyBCmp.class,
            ParallelChildManualFailAfterResumeCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    abstract static class AbstractParallelDispatchCmp extends AbstractAgentNodeComponent {

        @Autowired
        protected ChildAgentExecutor childAgentExecutor;

        protected abstract String dispatchGroupId();

        protected abstract List<AgentChildExecutionRequest> childRequests();

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentState parentState = flowContext.getState();
            List<String> waitingChildRunIds = parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS);
            if (waitingChildRunIds != null && !waitingChildRunIds.isEmpty()) {
                clearParentWaitingChildren(parentState);
                return;
            }
            List<String> interruptedChildRunIds = dispatchChildren(parentState, childRequests(), dispatchGroupId());
            if (!interruptedChildRunIds.isEmpty()) {
                this.agentRuntimeService.markWaitingChildren(parentState, interruptedChildRunIds, dispatchGroupId(), null,
                        parentState.getCurrentNodeId());
                throw new AgentInterruptException(InterruptType.MANUAL, "parallel child waiting", null);
            }
        }

        private List<String> dispatchChildren(AgentState parentState,
                                              List<AgentChildExecutionRequest> requests,
                                              String dispatchGroupId) {
            List<String> interruptedChildRunIds = new ArrayList<>();
            for (AgentChildExecutionRequest request : requests) {
                try {
                    this.childAgentExecutor.execute(parentState, request);
                }
                catch (AgentInterruptException interruptException) {
                    String childRunId = parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
                    if (childRunId == null || childRunId.isBlank()) {
                        throw interruptException;
                    }
                    interruptedChildRunIds.add(childRunId);
                    clearParentWaitingChildren(parentState);
                }
            }
            return interruptedChildRunIds;
        }

        private static void clearParentWaitingChildren(AgentState parentState) {
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_IDS);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_GROUP_ID);
        }
    }

    @LiteflowComponent("parallelDispatchSuccessCmp")
    static class ParallelDispatchSuccessCmp extends AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "parallel-success-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest("parallel-child-success-worker-a", "并行 child A", "worker-a"),
                    new AgentChildExecutionRequest("parallel-child-success-worker-b", "并行 child B", "worker-b"));
        }
    }

    @LiteflowComponent("parallelDispatchFailureCmp")
    static class ParallelDispatchFailureCmp extends AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "parallel-failure-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest("parallel-child-failure-worker-a", "并行 child A", "worker-a"),
                    new AgentChildExecutionRequest("parallel-child-failure-worker-b", "并行 child B", "worker-b"));
        }
    }

    @LiteflowComponent("parallelParentContinueCmp")
    static class ParallelParentContinueCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("parallel-parent-complete");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "parallel-parent-complete"));
        }
    }

    @LiteflowComponent("parallelChildManualInterruptCmp")
    static class ParallelChildManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "parallel child manual resume required", null);
            }
        }
    }

    @LiteflowComponent("parallelChildSuccessReplyACmp")
    static class ParallelChildSuccessReplyACmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("parallel-child-a-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "parallel-child-a-resumed"));
        }
    }

    @LiteflowComponent("parallelChildSuccessReplyBCmp")
    static class ParallelChildSuccessReplyBCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("parallel-child-b-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "parallel-child-b-resumed"));
        }
    }

    @LiteflowComponent("parallelChildManualFailAfterResumeCmp")
    static class ParallelChildManualFailAfterResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "parallel child manual resume required", null);
            }
            throw new IllegalStateException("parallel-child-b failed");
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
