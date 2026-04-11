package org.dw.ai.orchestration.liteflow;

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

import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/multi-level-child-phase-a-flow.el.xml",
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
class LiteflowMultiLevelChildIntegrationTest {

    private static final AttributeKey<String> CHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseA.childOutput", String.class);

    private static final AttributeKey<String> GRANDCHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseA.grandchildOutput", String.class);

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void shouldResumeGrandchildThenContinueChildThenParent() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("multi-level-child-phase-a-main", "u1", "s1", "phase-a skeleton"));

        assertThat(started.runId()).isNotBlank();
        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.root().runId()).isEqualTo(started.runId());
        assertThat(startedTree.runs()).hasSize(2);
        assertThat(startedTree.runs())
                .extracting(AgentRunView::workflowId)
                .containsExactlyInAnyOrder("multi-level-child-phase-a-child", "multi-level-child-phase-a-grandchild");

        AgentRunView childRun = startedTree.runs().stream()
                .filter(run -> "multi-level-child-phase-a-child".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();
        AgentRunView grandchildRun = startedTree.runs().stream()
                .filter(run -> "multi-level-child-phase-a-grandchild".equals(run.workflowId()))
                .findFirst()
                .orElseThrow();

        assertThat(childRun.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.INTERRUPTED);

        assertThatThrownBy(() -> this.agentGateway.resume(
                started.runId(),
                ResumeCommand.manual(Map.of("source", "wrong-root"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRun.runId());

        assertThatThrownBy(() -> this.agentGateway.resume(
                childRun.runId(),
                ResumeCommand.manual(Map.of("source", "wrong-child"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRun.runId());

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRun.runId(),
                ResumeCommand.manual(Map.of("source", "grandchild")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView rootCompleted = this.agentGateway.getRun(started.runId());
        assertThat(rootCompleted.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(rootCompleted.outputText()).isEqualTo("parent-after-child-after-grandchild-resumed");

        AgentRunTreeView completedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(completedTree.runs())
                .extracting(AgentRunView::workflowId, AgentRunView::status)
                .containsExactlyInAnyOrder(
                        tuple("multi-level-child-phase-a-child", AgentRunStatus.COMPLETED),
                        tuple("multi-level-child-phase-a-grandchild", AgentRunStatus.COMPLETED));
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowMultiLevelChildIntegrationTest.class)
    @Import({
            PhaseAParentDispatchCmp.class,
            PhaseAParentAfterCmp.class,
            PhaseAChildDispatchCmp.class,
            PhaseAChildAfterCmp.class,
            PhaseAGrandchildManualInterruptCmp.class,
            PhaseAGrandchildResumeCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("phaseAParentDispatchCmp")
    static class PhaseAParentDispatchCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("multi-level-child-phase-a-child", "child", "worker"));
            flowContext.getState().putAttribute(CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseAParentAfterCmp")
    static class PhaseAParentAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(CHILD_OUTPUT);
            String finalOutput = "parent-after-" + (childOutput == null ? "child" : childOutput);
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("phaseAChildDispatchCmp")
    static class PhaseAChildDispatchCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("multi-level-child-phase-a-grandchild", "grandchild",
                            "specialist"));
            flowContext.getState().putAttribute(GRANDCHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseAChildAfterCmp")
    static class PhaseAChildAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String grandchildOutput = flowContext.getState().getAttribute(GRANDCHILD_OUTPUT);
            String childOutput = "child-after-" + (grandchildOutput == null ? "grandchild" : grandchildOutput);
            flowContext.getState().updateOutputText(childOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childOutput));
        }
    }

    @LiteflowComponent("phaseAGrandchildManualInterruptCmp")
    static class PhaseAGrandchildManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(InterruptType.MANUAL, "grandchild manual resume required", null);
            }
        }
    }

    @LiteflowComponent("phaseAGrandchildResumeCmp")
    static class PhaseAGrandchildResumeCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("grandchild-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "grandchild-resumed"));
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
