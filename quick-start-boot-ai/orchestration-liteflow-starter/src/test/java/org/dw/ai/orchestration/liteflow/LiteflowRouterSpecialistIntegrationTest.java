package org.dw.ai.orchestration.liteflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.constant.AgentChildExecutionMetadataKeys;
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
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelGateway;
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
        "liteflow.rule-source=classpath*:liteflow/router-specialist-phase3-flow.el.xml",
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
class LiteflowRouterSpecialistIntegrationTest {

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private AgentStreamSubscriptionRegistry streamSubscriptionRegistry;

    @Test
    void shouldRouteToTimeSpecialist() throws Exception {
        List<AgentStreamEvent> publishedEvents = new ArrayList<>();
        AutoCloseable closeable = this.streamSubscriptionRegistry.registerListener(event -> true, publishedEvents::add);
        try {
            AgentResponse response = this.agentGateway.start(
                    new AgentRequest("router-specialist-main", "u-time", "s-time", "帮我查时间"));

            assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
            assertThat(response.outputText()).isEqualTo("time-specialist-finished");
            assertLifecycleEventsForRole(
                    response,
                    publishedEvents,
                    "time-specialist",
                    "routerInvokeTimeSpecialistCmp",
                    "time",
                    "time-specialist");
        }
        finally {
            closeable.close();
        }
    }

    @Test
    void shouldRouteToTodoSpecialist() throws Exception {
        List<AgentStreamEvent> publishedEvents = new ArrayList<>();
        AutoCloseable closeable = this.streamSubscriptionRegistry.registerListener(event -> true, publishedEvents::add);
        try {
            AgentResponse response = this.agentGateway.start(
                    new AgentRequest("router-specialist-main", "u-todo", "s-todo", "帮我创建待办"));

            assertThat(response.status()).isEqualTo(AgentRunStatus.COMPLETED);
            assertThat(response.outputText()).isEqualTo("todo-specialist-finished");
            assertLifecycleEventsForRole(
                    response,
                    publishedEvents,
                    "todo-specialist",
                    "routerInvokeTodoSpecialistCmp",
                    "todo",
                    "todo-specialist");
        }
        finally {
            closeable.close();
        }
    }

    private static void assertLifecycleEventsForRole(AgentResponse response,
                                                     List<AgentStreamEvent> publishedEvents,
                                                     String specialistRole,
                                                     String expectedRouteNodeId,
                                                     String expectedRouteKey,
                                                     String expectedSpecialistKind) {
        // 这里验证的是 child executor 产出的生命周期事件，而不是主链路 MESSAGE_COMPLETED。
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
                .hasSize(1)
                .contains(response.runId());
        assertThat(publishedEvents.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_STARTED)
                .map(AgentStreamEvent::agentId))
                .anyMatch(agentId -> agentId != null && agentId.contains(specialistRole));

        AgentStreamEvent spawnedEvent = publishedEvents.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_SPAWNED)
                .findFirst()
                .orElseThrow();
        assertThat(spawnedEvent.payload())
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("routeNodeId", expectedRouteNodeId)
                .containsEntry("routeKey", expectedRouteKey)
                .containsEntry("specialistKind", expectedSpecialistKind);

        AgentStreamEvent handoffEvent = publishedEvents.stream()
                .filter(event -> event.eventType() == AgentStreamEventType.AGENT_HANDOFF)
                .findFirst()
                .orElseThrow();
        assertThat(handoffEvent.payload())
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.map(String.class, Object.class))
                .containsEntry("routeNodeId", expectedRouteNodeId)
                .containsEntry("routeKey", expectedRouteKey)
                .containsEntry("specialistKind", expectedSpecialistKind);
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowRouterSpecialistIntegrationTest.class)
    @Import({
            RouterSpecialistSwitchCmp.class,
            RouterInvokeTimeSpecialistCmp.class,
            RouterInvokeTodoSpecialistCmp.class,
            TimeSpecialistReplyCmp.class,
            TodoSpecialistReplyCmp.class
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

    @LiteflowComponent("routerSpecialistSwitchCmp")
    static class RouterSpecialistSwitchCmp extends AbstractAgentSwitchComponent {

        @Override
        protected String doProcessSwitch(AgentFlowContext flowContext) {
            String input = flowContext.getState().getInputText();
            if (input != null && input.contains("待办")) {
                return "routerTodoRouteChain";
            }
            return "routerTimeRouteChain";
        }
    }

    @LiteflowComponent("routerInvokeTimeSpecialistCmp")
    static class RouterInvokeTimeSpecialistCmp extends AbstractAgentNodeComponent {

        @org.springframework.beans.factory.annotation.Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            // router 节点通过 ChildAgentExecutor 派发 time specialist，要求与父级共享同一 runId。
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(
                            "time-specialist",
                            flowContext.getState().getInputText(),
                            "time-specialist",
                            Map.of(
                                    AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "routerInvokeTimeSpecialistCmp",
                                    AgentChildExecutionMetadataKeys.ROUTE_KEY, "time",
                                    AgentChildExecutionMetadataKeys.SPECIALIST_KIND, "time-specialist")));
            AgentResponse childResponse = dispatchResult.childResponse();
            flowContext.getState().updateOutputText(childResponse.outputText());
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childResponse.outputText()));
        }
    }

    @LiteflowComponent("routerInvokeTodoSpecialistCmp")
    static class RouterInvokeTodoSpecialistCmp extends AbstractAgentNodeComponent {

        @org.springframework.beans.factory.annotation.Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            // router 节点通过 ChildAgentExecutor 派发 todo specialist，要求与父级共享同一 runId。
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(
                            "todo-specialist",
                            flowContext.getState().getInputText(),
                            "todo-specialist",
                            Map.of(
                                    AgentChildExecutionMetadataKeys.ROUTE_NODE_ID, "routerInvokeTodoSpecialistCmp",
                                    AgentChildExecutionMetadataKeys.ROUTE_KEY, "todo",
                                    AgentChildExecutionMetadataKeys.SPECIALIST_KIND, "todo-specialist")));
            AgentResponse childResponse = dispatchResult.childResponse();
            flowContext.getState().updateOutputText(childResponse.outputText());
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childResponse.outputText()));
        }
    }

    @LiteflowComponent("timeSpecialistReplyCmp")
    static class TimeSpecialistReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("time-specialist-finished");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "time-specialist-finished"));
        }
    }

    @LiteflowComponent("todoSpecialistReplyCmp")
    static class TodoSpecialistReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("todo-specialist-finished");
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "todo-specialist-finished"));
        }
    }
}
