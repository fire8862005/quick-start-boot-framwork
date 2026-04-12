package org.dw.ai.orchestration.liteflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;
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
        "liteflow.rule-source=classpath*:liteflow/phase-b-expanded-acceptance-flow.el.xml",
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
class LiteflowPhaseBExpandedAcceptanceIntegrationTest {

    private static final String ROOT_WORKFLOW = "phase-b-expanded-acceptance-main";
    private static final String CHILD_A_WORKFLOW = "phase-b-expanded-child-a";
    private static final String CHILD_B_WORKFLOW = "phase-b-expanded-child-b";
    private static final String GRANDCHILD_A1_WORKFLOW = "phase-b-expanded-grandchild-a1";
    private static final String GRANDCHILD_A2_WORKFLOW = "phase-b-expanded-grandchild-a2";

    @Autowired
    private AgentGateway agentGateway;

    // 组合型 all-success：保证 parent 只有在 child-a 的两个 grandchild 与 child-b 全部成功后才完成。
    @Test
    void shouldCompleteWhenAllBranchesSucceed() {
        AgentResponse started = startRoot("组合型 all-success 测试");
        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunIds()).hasSize(2);
        List<String> initialWaitingChildRunIds = List.copyOf(started.waitingChildRunIds());

        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childARunId = findRunIdByWorkflow(tree, CHILD_A_WORKFLOW);
        String childBRunId = findRunIdByWorkflow(tree, CHILD_B_WORKFLOW);

        AgentResponse childB = this.agentGateway.resume(childBRunId, ResumeCommand.manual(Map.of("outcome", "success")));
        assertThat(childB.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(childB.outputText()).isEqualTo("phase-b-expanded-child-b-success");

        AgentRunView parentAfterChildB = this.agentGateway.getRun(started.runId());
        assertThat(parentAfterChildB.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(parentAfterChildB.waitingChildRunIds()).containsExactlyElementsOf(initialWaitingChildRunIds);

        AgentRunView childAWaiting = this.agentGateway.getRun(childARunId);
        assertThat(childAWaiting.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(childAWaiting.waitingChildRunIds()).hasSize(2);

        AgentRunTreeView treeAfterChildB = this.agentGateway.getRunTree(started.runId());
        String grandchildA1RunId = findRunIdByWorkflow(treeAfterChildB, GRANDCHILD_A1_WORKFLOW);
        String grandchildA2RunId = findRunIdByWorkflow(treeAfterChildB, GRANDCHILD_A2_WORKFLOW);

        AgentResponse grandchildA1 = this.agentGateway.resume(
                grandchildA1RunId,
                ResumeCommand.manual(Map.of("outcome", "success")));
        assertThat(grandchildA1.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(grandchildA1.outputText()).isEqualTo(GRANDCHILD_A1_WORKFLOW + "-success");

        AgentRunView childAAfterFirstGrandchild = this.agentGateway.getRun(childARunId);
        assertThat(childAAfterFirstGrandchild.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        AgentResponse grandchildA2 = this.agentGateway.resume(
                grandchildA2RunId,
                ResumeCommand.manual(Map.of("outcome", "success")));
        assertThat(grandchildA2.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childACompleted = this.agentGateway.getRun(childARunId);
        assertThat(childACompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(childACompleted.outputText()).isEqualTo("phase-b-expanded-child-a-complete");

        AgentRunView parentCompleted = this.agentGateway.getRun(started.runId());
        assertThat(parentCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parentCompleted.outputText()).isEqualTo("phase-b-expanded-root-complete");
        assertThat(parentCompleted.waitingChildRunIds()).containsExactlyElementsOf(initialWaitingChildRunIds);
    }

    // nested branch failure：grandchild a1 失败后 child-a 与 root 相继失败。
    @Test
    void shouldFailWhenGrandchildA1Fails() {
        AgentResponse started = startRoot("nested branch failure 测试");
        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childARunId = findRunIdByWorkflow(tree, CHILD_A_WORKFLOW);
        String childBRunId = findRunIdByWorkflow(tree, CHILD_B_WORKFLOW);

        AgentResponse childB = this.agentGateway.resume(childBRunId, ResumeCommand.manual(Map.of("outcome", "success")));
        assertThat(childB.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunTreeView treeAfterChildB = this.agentGateway.getRunTree(started.runId());
        String grandchildA1RunId = findRunIdByWorkflow(treeAfterChildB, GRANDCHILD_A1_WORKFLOW);

        AgentResponse grandchildA1 = this.agentGateway.resume(
                grandchildA1RunId,
                ResumeCommand.manual(Map.of("outcome", "fail")));
        assertThat(grandchildA1.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(grandchildA1.errorMessage()).contains("phase-b-expanded-grandchild-a1");

        AgentRunView childAFailed = this.agentGateway.getRun(childARunId);
        assertThat(childAFailed.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView parentFailed = this.agentGateway.getRun(started.runId());
        assertThat(parentFailed.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(parentFailed.errorMessage()).contains("phase-b-expanded-grandchild-a1");
    }

    // sibling branch failure：child-b 失败后 parent 应立即失败，child-a 后续完成不能改变根状态。
    @Test
    void shouldKeepRootFailedWhenChildBFails() {
        AgentResponse started = startRoot("sibling branch failure 测试");
        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childARunId = findRunIdByWorkflow(tree, CHILD_A_WORKFLOW);
        String childBRunId = findRunIdByWorkflow(tree, CHILD_B_WORKFLOW);
        String grandchildA1RunId = findRunIdByWorkflow(tree, GRANDCHILD_A1_WORKFLOW);
        String grandchildA2RunId = findRunIdByWorkflow(tree, GRANDCHILD_A2_WORKFLOW);

        AgentResponse childBFailure = this.agentGateway.resume(
                childBRunId,
                ResumeCommand.manual(Map.of("outcome", "fail")));
        assertThat(childBFailure.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(childBFailure.errorMessage()).contains("phase-b-expanded-child-b");

        AgentRunView parentFailedAfterSibling = this.agentGateway.getRun(started.runId());
        assertThat(parentFailedAfterSibling.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView childAWaiting = this.agentGateway.getRun(childARunId);
        assertThat(childAWaiting.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        this.agentGateway.resume(grandchildA1RunId, ResumeCommand.manual(Map.of("outcome", "success")));
        this.agentGateway.resume(grandchildA2RunId, ResumeCommand.manual(Map.of("outcome", "success")));

        AgentRunView childACompleted = this.agentGateway.getRun(childARunId);
        assertThat(childACompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView parentStillFailed = this.agentGateway.getRun(started.runId());
        assertThat(parentStillFailed.status()).isEqualTo(AgentRunStatus.FAILED);
    }

    // 启动 acceptance 主链路，复用统一的 workflowId 与上下文。
    private AgentResponse startRoot(String input) {
        return this.agentGateway.start(new AgentRequest(ROOT_WORKFLOW, "u1", "s1", input));
    }

    // 从 run tree 中定位特定 workflow 的 runId，便于后续 resume。
    private static String findRunIdByWorkflow(AgentRunTreeView tree, String workflowId) {
        return tree.runs().stream()
                .filter(run -> workflowId.equals(run.workflowId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未能找到 workflow: " + workflowId))
                .runId();
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowPhaseBExpandedAcceptanceIntegrationTest.class)
    @Import({
            PhaseBExpandedParentDispatchCmp.class,
            PhaseBExpandedParentContinueCmp.class,
            PhaseBExpandedChildADispatchCmp.class,
            PhaseBExpandedChildAContinueCmp.class,
            PhaseBExpandedManualInterruptCmp.class,
            PhaseBExpandedChildBResultCmp.class,
            PhaseBExpandedGrandchildResultCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("phaseBExpandedParentDispatchCmp")
    static class PhaseBExpandedParentDispatchCmp extends AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "phase-b-expanded-parent-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest(CHILD_A_WORKFLOW, "child-a", "child-a"),
                    new AgentChildExecutionRequest(CHILD_B_WORKFLOW, "child-b", "child-b"));
        }
    }

    @LiteflowComponent("phaseBExpandedParentContinueCmp")
    static class PhaseBExpandedParentContinueCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("phase-b-expanded-root-complete");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "phase-b-expanded-root-complete"));
        }
    }

    @LiteflowComponent("phaseBExpandedChildADispatchCmp")
    static class PhaseBExpandedChildADispatchCmp extends AbstractParallelDispatchCmp {

        @Override
        protected String dispatchGroupId() {
            return "phase-b-expanded-grandchild-group";
        }

        @Override
        protected List<AgentChildExecutionRequest> childRequests() {
            return List.of(
                    new AgentChildExecutionRequest(GRANDCHILD_A1_WORKFLOW, "grandchild-a1", "specialist"),
                    new AgentChildExecutionRequest(GRANDCHILD_A2_WORKFLOW, "grandchild-a2", "specialist"));
        }
    }

    @LiteflowComponent("phaseBExpandedChildAContinueCmp")
    static class PhaseBExpandedChildAContinueCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("phase-b-expanded-child-a-complete");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "phase-b-expanded-child-a-complete"));
        }
    }

    // 手工 resume 节点，确保 child 与 grandchild 需要人工触发恢复。
    @LiteflowComponent("phaseBExpandedManualInterruptCmp")
    static class PhaseBExpandedManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "phase-b-expanded manual resume required", null);
            }
        }
    }

    // child-b 最终处理逻辑：根据 resume payload 决定统一成功或抛出失败。
    @LiteflowComponent("phaseBExpandedChildBResultCmp")
    static class PhaseBExpandedChildBResultCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            ResumeCommand resume = flowContext.getState().getResumeCommand();
            if (isFailOutcome(resume)) {
                flowContext.getState().clearResumeCommand();
                throw new IllegalStateException("phase-b-expanded-child-b failed");
            }
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("phase-b-expanded-child-b-success");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "phase-b-expanded-child-b-success"));
        }
    }

    // grandchild 的回复逻辑，支持 success 与 fail 两种 outcome。
    @LiteflowComponent("phaseBExpandedGrandchildResultCmp")
    static class PhaseBExpandedGrandchildResultCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            ResumeCommand resume = flowContext.getState().getResumeCommand();
            flowContext.getState().clearResumeCommand();
            if (isFailOutcome(resume)) {
                throw new IllegalStateException(flowContext.getState().getWorkflowId() + " failed");
            }
            String workflowId = flowContext.getState().getWorkflowId();
            String message = workflowId + "-success";
            flowContext.getState().updateOutputText(message);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, message));
        }
    }

    // 并发 child 派发基类：负责记录 WAITING_CHILD 并在恢复后避免重复派发。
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
                throw new AgentInterruptException(InterruptType.MANUAL, "phase-b-expanded child waiting", null);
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
            if (parentState == null) {
                return;
            }
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID);
            parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID);
        }
    }

    // 简易模型网关供集成测试用，避免真实模型请求。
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

    // 判断恢复命令中是否已经携带了 fail 指令。
    private static boolean isFailOutcome(ResumeCommand resume) {
        if (resume == null) {
            return false;
        }
        Object outcome = resume.payload() == null ? null : resume.payload().get("outcome");
        return outcome != null && "fail".equals(String.valueOf(outcome));
    }
}
