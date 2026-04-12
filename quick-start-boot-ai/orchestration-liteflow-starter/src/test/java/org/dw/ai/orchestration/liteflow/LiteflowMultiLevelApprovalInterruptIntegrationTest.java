package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentChildDispatchResult;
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
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.model.ResumeCommandType;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/multi-level-approval-interrupt-phase-c-flow.el.xml",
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
class LiteflowMultiLevelApprovalInterruptIntegrationTest {

    private static final AttributeKey<String> CHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseC.childOutput", String.class);

    private static final AttributeKey<String> GRANDCHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseC.grandchildOutput", String.class);

    private static final AttributeKey<ApprovalDecision> GRANDCHILD_APPROVAL_DECISION =
            AttributeKey.valueOf("test.phaseC.grandchildApprovalDecision", ApprovalDecision.class);

    private static final String ROOT_MAIN_MANUAL = "multi-level-approval-interrupt-phase-c-main-manual";
    private static final String ROOT_MAIN_APPROVAL_SUCCESS =
            "multi-level-approval-interrupt-phase-c-main-approval-success";
    private static final String ROOT_MAIN_APPROVAL_FAILURE =
            "multi-level-approval-interrupt-phase-c-main-approval-failure";
    private static final String CHILD_MANUAL = "multi-level-approval-interrupt-phase-c-child-manual";
    private static final String CHILD_APPROVAL = "multi-level-approval-interrupt-phase-c-child-approval";
    private static final String GRANDCHILD_MANUAL =
            "multi-level-approval-interrupt-phase-c-grandchild-manual";
    private static final String GRANDCHILD_APPROVAL =
            "multi-level-approval-interrupt-phase-c-grandchild-approval";

    private static final String GRANDCHILD_FAIL_AFTER_APPROVAL_ATTR = "grandchildFailAfterApproval";

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void manualInterruptRequiresGrandchildResume() {
        AgentResponse started = startRoot(ROOT_MAIN_MANUAL, "manual scenario");
        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_MANUAL);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_MANUAL);

        AgentRunView childRun = this.agentGateway.getRun(childRunId);
        AgentRunView grandchildRun = this.agentGateway.getRun(grandchildRunId);
        assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

        assertThatThrownBy(() -> this.agentGateway.resume(
                started.runId(),
                ResumeCommand.manual(Map.of("source", "wrong-root"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRunId);
        assertThatThrownBy(() -> this.agentGateway.resume(
                childRunId,
                ResumeCommand.manual(Map.of("source", "wrong-child"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRunId);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.manual(Map.of("source", "grandchild")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView rootCompleted = this.agentGateway.getRun(started.runId());
        assertThat(rootCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(rootCompleted.outputText()).isEqualTo("parent-after-child-after-grandchild-manual-resumed");
    }

    @Test
    void approvalInterruptResumesOnlyAfterGrandchildApproval() {
        AgentResponse started = startRoot(ROOT_MAIN_APPROVAL_SUCCESS, "approval success scenario");
        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_APPROVAL);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_APPROVAL);

        AgentRunView grandchildRun = this.agentGateway.getRun(grandchildRunId);
        assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
        assertThat(grandchildRun.pendingApproval()).isNotNull();

        assertThatThrownBy(() -> this.agentGateway.resume(
                childRunId,
                ResumeCommand.manual(Map.of("source", "wrong-child"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRunId);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "approval-success")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childCompleted = this.agentGateway.getRun(childRunId);
        assertThat(childCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(childCompleted.outputText()).isEqualTo("child-after-grandchild-approval-resumed");

        AgentRunView rootCompleted = this.agentGateway.getRun(started.runId());
        assertThat(rootCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(rootCompleted.outputText()).isEqualTo("parent-after-child-after-grandchild-approval-resumed");
    }

    @Test
    void approvalRejectOrFailureFailsParentAndRoot() {
        assertApprovalFailureFlow("approval-failure-rejected", ApprovalDecision.REJECTED, false);
        assertApprovalFailureFlow("approval-failure-post-approval", ApprovalDecision.APPROVED, true);
    }

    private void assertApprovalFailureFlow(String input,
                                          ApprovalDecision decision,
                                          boolean expectFailFlag) {
        AgentResponse started = startRoot(ROOT_MAIN_APPROVAL_FAILURE, input);
        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_APPROVAL);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_APPROVAL);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.approval(decision, Map.of("source", "approval-failure")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
        if (decision == ApprovalDecision.REJECTED) {
            assertThat(resumedGrandchild.errorMessage()).contains("rejected");
        }
        else if (expectFailFlag) {
            assertThat(resumedGrandchild.errorMessage()).contains("post-approval");
        }

        AgentRunView childRun = this.agentGateway.getRun(childRunId);
        assertThat(childRun.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView rootRun = this.agentGateway.getRun(started.runId());
        assertThat(rootRun.status()).isEqualTo(AgentRunStatus.FAILED);
    }

    private AgentResponse startRoot(String workflow, String input) {
        return this.agentGateway.start(new AgentRequest(workflow, "u1", "s1", input));
    }

    private static String findRunIdByWorkflow(AgentRunTreeView tree, String workflowId) {
        return tree.runs().stream()
                .filter(run -> workflowId.equals(run.workflowId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未能找到 workflow: " + workflowId))
                .runId();
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowMultiLevelApprovalInterruptIntegrationTest.class)
    @Import({
            PhaseCParentDispatchManualChildCmp.class,
            PhaseCParentDispatchApprovalChildCmp.class,
            PhaseCParentDispatchApprovalFailureChildCmp.class,
            PhaseCParentAfterCmp.class,
            PhaseCChildDispatchManualGrandchildCmp.class,
            PhaseCChildDispatchApprovalGrandchildCmp.class,
            PhaseCChildAfterCmp.class,
            PhaseCGrandchildManualInterruptCmp.class,
            PhaseCGrandchildManualResumeCmp.class,
            PhaseCGrandchildApprovalInterruptCmp.class,
            PhaseCGrandchildApprovalOutcomeCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("phaseCParentDispatchManualChildCmp")
    static class PhaseCParentDispatchManualChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(CHILD_MANUAL, "manual child", "worker"));
            flowContext.getState().putAttribute(CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseCParentDispatchApprovalChildCmp")
    static class PhaseCParentDispatchApprovalChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(CHILD_APPROVAL, "approval child", "worker"));
            flowContext.getState().putAttribute(CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseCParentDispatchApprovalFailureChildCmp")
    static class PhaseCParentDispatchApprovalFailureChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            Map<String, Object> childAttributes = Map.of();
            String inputText = flowContext.getState().getInputText();
            if (inputText != null && inputText.contains("post-approval")) {
                childAttributes = Map.of(GRANDCHILD_FAIL_AFTER_APPROVAL_ATTR, Boolean.TRUE);
            }
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(CHILD_APPROVAL, "approval child", "worker", childAttributes));
            flowContext.getState().putAttribute(CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseCParentAfterCmp")
    static class PhaseCParentAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(CHILD_OUTPUT);
            String finalOutput = "parent-after-" + (childOutput == null ? "child" : childOutput);
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("phaseCChildDispatchManualGrandchildCmp")
    static class PhaseCChildDispatchManualGrandchildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(GRANDCHILD_MANUAL, "manual grandchild", "specialist"));
            flowContext.getState().putAttribute(GRANDCHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseCChildDispatchApprovalGrandchildCmp")
    static class PhaseCChildDispatchApprovalGrandchildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(
                            GRANDCHILD_APPROVAL,
                            "approval grandchild",
                            "specialist",
                            copyGrandchildAttributes(flowContext)));
            flowContext.getState().putAttribute(GRANDCHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }

        // 重新传递 child 初始化时的属性，确保后续节点能感知是否需要故意失败。
        private Map<String, Object> copyGrandchildAttributes(AgentFlowContext flowContext) {
            Map<String, Object> original = flowContext.getState()
                    .getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES);
            if (original == null || original.isEmpty()) {
                return Map.of();
            }
            return Map.copyOf(original);
        }
    }

    @LiteflowComponent("phaseCChildAfterCmp")
    static class PhaseCChildAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String grandchildOutput = flowContext.getState().getAttribute(GRANDCHILD_OUTPUT);
            String childOutput = "child-after-" + (grandchildOutput == null ? "grandchild" : grandchildOutput);
            flowContext.getState().updateOutputText(childOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childOutput));
        }
    }

    @LiteflowComponent("phaseCGrandchildManualInterruptCmp")
    static class PhaseCGrandchildManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "grandchild manual resume required", null);
            }
        }
    }

    @LiteflowComponent("phaseCGrandchildManualResumeCmp")
    static class PhaseCGrandchildManualResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            String output = "grandchild-manual-resumed";
            flowContext.getState().updateOutputText(output);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, output));
        }
    }

    @LiteflowComponent("phaseCGrandchildApprovalInterruptCmp")
    static class PhaseCGrandchildApprovalInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentState state = flowContext.getState();
            ResumeCommand resume = state.getResumeCommand();
            if (resume != null && resume.type() == ResumeCommandType.APPROVAL) {
                state.putAttribute(GRANDCHILD_APPROVAL_DECISION, resume.approvalDecision());
                state.clearResumeCommand();
                state.clearPendingApproval();
                return;
            }
            ApprovalRequest approvalRequest = new ApprovalRequest(
                    AgentIds.newId(),
                    state.getRunId(),
                    state.getWorkflowId(),
                    "grandchild approval required",
                    "请审批 grandchild 继续执行",
                    LocalDateTime.now(),
                    Map.of("nodeId", getNodeId()));
            state.awaitApproval(approvalRequest);
            throw new AgentInterruptException(InterruptType.APPROVAL, approvalRequest.message(), approvalRequest);
        }
    }

    @LiteflowComponent("phaseCGrandchildApprovalOutcomeCmp")
    static class PhaseCGrandchildApprovalOutcomeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentState state = flowContext.getState();
            ApprovalDecision decision = state.getAttribute(GRANDCHILD_APPROVAL_DECISION);
            if (decision == null) {
                throw new IllegalStateException("缺失审批决策");
            }
            if (decision == ApprovalDecision.REJECTED) {
                throw new IllegalStateException("grandchild approval rejected");
            }
            // 读取 grandchild 运行时的属性，判断是否需要在审批通过后故意失败。
            boolean failAfterApproval = Optional.ofNullable(state
                            .getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES))
                    .map(attrs -> Boolean.TRUE.equals(attrs.get(GRANDCHILD_FAIL_AFTER_APPROVAL_ATTR)))
                    .orElse(false);
            if (failAfterApproval) {
                throw new IllegalStateException("grandchild post-approval failure");
            }
            state.updateOutputText("grandchild-approval-resumed");
            state.appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "grandchild-approval-resumed"));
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
