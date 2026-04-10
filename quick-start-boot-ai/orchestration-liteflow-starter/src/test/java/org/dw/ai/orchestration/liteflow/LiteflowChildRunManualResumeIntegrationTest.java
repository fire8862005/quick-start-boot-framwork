package org.dw.ai.orchestration.liteflow;

import java.util.List;
import java.util.Map;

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

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/child-run-manual-resume.el.xml",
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
class LiteflowChildRunManualResumeIntegrationTest {

    private static final AttributeKey<String> LAST_CHILD_OUTPUT =
            AttributeKey.valueOf("test.lastChildOutput", String.class);

    @Autowired
    private AgentGateway agentGateway;

    @Test
    void shouldResumeChildRunAndThenContinueParentRun() {
        AgentResponse started = this.agentGateway.start(
                new AgentRequest("child-run-manual-resume-main", "u1", "s1", "请继续执行"));

        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);
        assertThat(started.waitingChildRunId()).isNotBlank();

        AgentRunTreeView startedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(startedTree.runs())
                .singleElement()
                .satisfies(child -> {
                    assertThat(child.runId()).isEqualTo(started.waitingChildRunId());
                    assertThat(child.status()).isEqualTo(AgentRunStatus.INTERRUPTED);
                });

        assertThatThrownBy(() -> this.agentGateway.resume(
                started.runId(),
                ResumeCommand.manual(Map.of("source", "wrong-target"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(started.waitingChildRunId());

        AgentResponse resumedChild = this.agentGateway.resume(
                started.waitingChildRunId(),
                ResumeCommand.manual(Map.of("source", "manual")));

        assertThat(resumedChild.runId()).isEqualTo(started.waitingChildRunId());
        assertThat(resumedChild.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(resumedChild.outputText()).isEqualTo("child-resumed");

        AgentRunView parent = this.agentGateway.getRun(started.runId());
        assertThat(parent.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(parent.outputText()).isEqualTo("parent-continue-after-child-resumed");

        AgentRunTreeView completedTree = this.agentGateway.getRunTree(started.runId());
        assertThat(completedTree.runs())
                .singleElement()
                .satisfies(child -> assertThat(child.status()).isEqualTo(AgentRunStatus.COMPLETED));
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowChildRunManualResumeIntegrationTest.class)
    @Import({
            ParentDispatchChildCmp.class,
            ParentContinueCmp.class,
            ChildManualInterruptCmp.class,
            ChildResumeReplyCmp.class
    })
    static class TestApplication {

        @Bean
        NoopModelGateway modelGateway() {
            return new NoopModelGateway();
        }
    }

    @LiteflowComponent("parentDispatchChildCmp")
    static class ParentDispatchChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("child-run-manual-worker", "继续", "worker"));
            AgentResponse childResponse = dispatchResult.childResponse();
            flowContext.getState().putAttribute(LAST_CHILD_OUTPUT, childResponse.outputText());
        }
    }

    @LiteflowComponent("parentContinueCmp")
    static class ParentContinueCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(LAST_CHILD_OUTPUT);
            String finalOutput = "parent-continue-after-" + childOutput;
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("childManualInterruptCmp")
    static class ChildManualInterruptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            if (flowContext.getState().getResumeCommand() == null) {
                throw new AgentInterruptException(org.dw.ai.api.model.InterruptType.MANUAL,
                        "child manual resume required", null);
            }
        }
    }

    @LiteflowComponent("childResumeReplyCmp")
    static class ChildResumeReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().clearResumeCommand();
            flowContext.getState().updateOutputText("child-resumed");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "child-resumed"));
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
