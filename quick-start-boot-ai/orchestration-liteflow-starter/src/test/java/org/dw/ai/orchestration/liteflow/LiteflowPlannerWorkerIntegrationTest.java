package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/planner-worker-phase3-flow.el.xml",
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
class LiteflowPlannerWorkerIntegrationTest {

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private AgentStreamSubscriptionRegistry streamSubscriptionRegistry;

    @Test
    void shouldExecutePlannerThenWorkerWithinSameRun() throws Exception {
        List<AgentStreamEvent> publishedEvents = new ArrayList<>();
        AutoCloseable closeable = this.streamSubscriptionRegistry.registerListener(event -> true, publishedEvents::add);
        try {
            AgentResponse response = this.agentGateway.start(
                    new AgentRequest("planner-worker-main", "u1", "s1", "plan and execute"));

            assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
            assertThat(response.outputText()).isEqualTo("worker-finished");
            assertThat(publishedEvents)
                    .extracting(AgentStreamEvent::eventType)
                    .containsSubsequence(
                            AgentStreamEventType.AGENT_SPAWNED,
                            AgentStreamEventType.AGENT_HANDOFF,
                            AgentStreamEventType.AGENT_STARTED,
                            AgentStreamEventType.AGENT_COMPLETED);
            assertThat(publishedEvents.stream()
                    .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
                    .map(AgentStreamEvent::runId)
                    .distinct())
                    .hasSize(1);
            assertThat(publishedEvents.stream()
                    .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
                    .map(AgentStreamEvent::runId)
                    .findFirst())
                    .hasValue(response.runId());
        }
        finally {
            closeable.close();
        }
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowPlannerWorkerIntegrationTest.class)
    @Import({
            PlannerSpawnWorkerCmp.class,
            WorkerReplyCmp.class
    })
    static class TestApplication {

        @org.springframework.context.annotation.Bean
        ModelGateway modelGateway() {
            return new ModelGateway() {
                @Override
                public AgentModelChatResponse chat(AgentModelChatRequest request) {
                    return new AgentModelChatResponse("", List.of(), null, null);
                }

                @Override
                public float[] embed(String text) {
                    return new float[]{1.0f};
                }
            };
        }

        @org.springframework.context.annotation.Bean
        StreamingModelGateway streamingModelGateway() {
            return new StreamingModelGateway() {
                @Override
                public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
                    sink.onEvent(new ModelStreamEvent(
                            ModelStreamEventType.TEXT_DELTA,
                            ModelStreamPayloadType.TEXT_DELTA,
                            java.util.Map.of("text", ""),
                            1L));
                    sink.onComplete();
                }
            };
        }
    }

    @LiteflowComponent("plannerSpawnWorkerCmp")
    static class PlannerSpawnWorkerCmp extends AbstractAgentNodeComponent {

        @org.springframework.beans.factory.annotation.Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest("worker-analysis", "summarize user intent", "worker"));
            AgentResponse childResponse = dispatchResult.childResponse();
            flowContext.getState().updateOutputText(childResponse.outputText());
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childResponse.outputText()));
        }
    }

    @LiteflowComponent("workerReplyCmp")
    static class WorkerReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("worker-finished");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "worker-finished"));
        }
    }
}
