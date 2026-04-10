package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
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

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/child-run-approval.el.xml",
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
class LiteflowChildRunApprovalIntegrationTest {

    private static final AttributeKey<String> LAST_CHILD_OUTPUT =
            AttributeKey.valueOf("test.childApproval.lastChildOutput", String.class);

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void shouldKeepParentWaitingChildWhileChildApprovalCompletes() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("child-run-approval-main", "u1", "s1", "请继续执行"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunId()).isNotBlank();
        assertThat(started.approvalRequest()).isNull();

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.runs())
                .singleElement()
                .satisfies(child -> {
                    assertThat(child.runId()).isEqualTo(started.waitingChildRunId());
                    assertThat(child.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
                    assertThat(child.pendingApproval()).isNotNull();
                });

        AgentResponse resumedChild = this.agentGateway.resume(
                started.waitingChildRunId(),
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "manual")));

        assertThat(resumedChild.runId()).isEqualTo(started.waitingChildRunId());
        assertThat(resumedChild.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumedChild.outputText()).isEqualTo("child-approved");

        AgentRunView parent = this.agentGateway.getRun(started.runId());
        assertThat(parent.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parent.outputText()).isEqualTo("parent-continue-after-child-approved");
        assertThat(parent.pendingApproval()).isNull();
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowChildRunApprovalIntegrationTest.class)
    @Import({
            ParentDispatchApprovalChildCmp.class,
            ParentContinueAfterApprovalCmp.class,
            ChildApprovalInterruptCmp.class,
            ChildApprovalReplyCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("parentDispatchApprovalChildCmp")
    static class ParentDispatchApprovalChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("child-run-approval-worker", "继续", "worker"));
            flowContext.getState().putAttribute(LAST_CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("parentContinueAfterApprovalCmp")
    static class ParentContinueAfterApprovalCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(LAST_CHILD_OUTPUT);
            String finalOutput = "parent-continue-after-" + (childOutput == null ? "child" : childOutput);
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("childApprovalInterruptCmp")
    static class ChildApprovalInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentState state = flowContext.getState();
            if (state.getResumeCommand() != null && state.getResumeCommand().type() == ResumeCommandType.APPROVAL) {
                return;
            }
            ApprovalRequest approvalRequest = new ApprovalRequest(
                    AgentIds.newId(),
                    state.getRunId(),
                    state.getWorkflowId(),
                    "child approval required",
                    "请审批 child run",
                    LocalDateTime.now(),
                    Map.of("nodeId", getNodeId()));
            state.awaitApproval(approvalRequest);
            throw new AgentInterruptException(InterruptType.APPROVAL, approvalRequest.message(), approvalRequest);
        }
    }

    @LiteflowComponent("childApprovalReplyCmp")
    static class ChildApprovalReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().clearPendingApproval();
            flowContext.getState().updateOutputText("child-approved");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "child-approved"));
        }
    }

    static class NoopModelGateway implements ModelGateway, StreamingModelGateway {

        @Override
        public org.dw.ai.api.model.AgentModelChatResponse chat(org.dw.ai.api.model.AgentModelChatRequest request) {
            return new org.dw.ai.api.model.AgentModelChatResponse("", List.of(), null, null);
        }

        @Override
        public void streamChat(org.dw.ai.api.model.AgentModelChatRequest request, ModelStreamSink sink) {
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
