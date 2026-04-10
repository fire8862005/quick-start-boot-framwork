package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.dw.ai.orchestration.liteflow.cmp.AgentApprovalComponent;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/child-run-approval-resume.el.xml",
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
class LiteflowChildRunApprovalResumeIntegrationTest {

    private static final AttributeKey<String> LAST_CHILD_OUTPUT =
            AttributeKey.valueOf("test.childApprovalResume.lastChildOutput", String.class);

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private RecordingApprovalGateway approvalGateway;

    @Test
    void shouldGuideApproversToTheChildRunAndCompleteBothSides() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("child-run-approval-resume-main", "u1", "s1", "请继续执行"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        String waitingChildRunId = started.waitingChildRunId();
        assertThat(waitingChildRunId).isNotBlank();
        assertThat(started.approvalRequest()).isNull();

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.runs())
                .singleElement()
                .satisfies(child -> {
                    assertThat(child.runId()).isEqualTo(waitingChildRunId);
                    assertThat(child.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
                    assertThat(child.pendingApproval()).isNotNull();
                });

        ApprovalRequest approvalRequest = this.approvalGateway.lastRequest();
        assertThat(this.approvalGateway.getSubmitCount()).isEqualTo(1);
        assertThat(approvalRequest).isNotNull();
        assertThat(approvalRequest.runId()).isEqualTo(waitingChildRunId);
        assertThat(approvalRequest.title()).containsIgnoringCase("child approval");
        assertThat(approvalRequest.message()).contains(waitingChildRunId);

        assertThatThrownBy(() -> this.agentGateway.resume(
                started.runId(),
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "parent"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(waitingChildRunId);

        AgentRunView parentAfterIllegalResume = this.agentGateway.getRun(started.runId());
        assertThat(parentAfterIllegalResume.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(parentAfterIllegalResume.waitingChildRunId()).isEqualTo(waitingChildRunId);
        assertThat(this.approvalGateway.getSubmitCount()).isEqualTo(1);

        AgentRunView childBeforeResume = this.agentGateway.getRun(waitingChildRunId);
        assertThat(childBeforeResume.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
        assertThat(childBeforeResume.pendingApproval()).isNotNull();

        AgentRunTreeView treeAfterIllegalResume = this.agentGateway.getRunTree(started.runId());
        assertThat(treeAfterIllegalResume.runs())
                .singleElement()
                .satisfies(child -> {
                    assertThat(child.runId()).isEqualTo(waitingChildRunId);
                    assertThat(child.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
                    assertThat(child.pendingApproval()).isNotNull();
                });

        AgentResponse resumedChild = this.agentGateway.resume(
                waitingChildRunId,
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "child")));

        assertThat(resumedChild.runId()).isEqualTo(waitingChildRunId);
        assertThat(resumedChild.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumedChild.outputText()).isEqualTo("child-approved");

        AgentRunView parent = this.agentGateway.getRun(started.runId());
        assertThat(parent.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parent.outputText()).isEqualTo("parent-continue-after-child-approved");
        assertThat(parent.pendingApproval()).isNull();
        assertThat(parent.waitingChildRunId()).isNull();

        AgentRunTreeView completedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(completedTree.runs())
                .singleElement()
                .satisfies(child -> assertThat(child.status()).isEqualTo(AgentRunStatus.COMPLETED));
        AgentRunView childAfterCompletion = this.agentGateway.getRun(waitingChildRunId);
        assertThat(childAfterCompletion.pendingApproval()).isNull();
        assertThat(this.approvalGateway.getSubmitCount()).isEqualTo(1);
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowChildRunApprovalResumeIntegrationTest.class)
    @Import({
            ParentDispatchChildResumeCmp.class,
            ParentContinueChildAfterApprovalCmp.class,
            AgentApprovalComponent.class,
            ChildApprovalSetupCmp.class,
            ChildApprovalReplyResumeCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }

        @Bean
        RecordingApprovalGateway approvalGateway() {
            return new RecordingApprovalGateway();
        }
    }

    @LiteflowComponent("parentDispatchChildResumeCmp")
    static class ParentDispatchChildResumeCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("child-run-approval-resume-worker", "继续", "worker"));
            flowContext.getState().putAttribute(LAST_CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("parentContinueChildAfterApprovalCmp")
    static class ParentContinueChildAfterApprovalCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(LAST_CHILD_OUTPUT);
            String finalOutput = "parent-continue-after-" + (childOutput == null ? "child" : childOutput);
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("childApprovalReplyResumeCmp")
    static class ChildApprovalReplyResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("child-approved");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "child-approved"));
        }
    }

    @LiteflowComponent("childApprovalSetupCmp")
    static class ChildApprovalSetupCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentState state = flowContext.getState();
            state.putAttribute(AgentStateAttributeKeys.APPROVAL_TITLE, "child approval required");
            state.putAttribute(AgentStateAttributeKeys.APPROVAL_MESSAGE, "请审批 child run " + state.getRunId());
            state.putAttribute(AgentStateAttributeKeys.APPROVAL_APPROVED_TARGET, "childApprovalReplyResumeCmp");
            state.putAttribute(AgentStateAttributeKeys.APPROVAL_REJECTED_TARGET, "agentFinalizeCmp");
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

    static class RecordingApprovalGateway implements ApprovalGateway {

        private final AtomicReference<ApprovalRequest> lastRequest = new AtomicReference<>();
        private final AtomicInteger submitCount = new AtomicInteger();

        @Override
        public void submit(ApprovalRequest request) {
            this.lastRequest.set(request);
            this.submitCount.incrementAndGet();
        }

        @Override
        public ResumeCommand toResumeCommand(String runId, ResumeCommand decision) {
            return decision;
        }

        ApprovalRequest lastRequest() {
            return this.lastRequest.get();
        }

        int getSubmitCount() {
            return this.submitCount.get();
        }
    }
}
