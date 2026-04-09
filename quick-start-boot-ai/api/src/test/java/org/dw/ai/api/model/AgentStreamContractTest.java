package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.constant.AgentChildExecutionMetadataKeys;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.AgentStreamListener;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AgentStreamContractTest {

    @Test
    void shouldExposeStableAgentStreamEnvelope() {
        AgentStreamEvent event = new AgentStreamEvent(
                "evt-1",
                "run-1",
                "wf-1",
                "agent-main",
                "agent-parent",
                "agent-root",
                "agentToolLoopCmp",
                "stream-1",
                null,
                1L,
                AgentStreamEventType.MODEL_TEXT_DELTA,
                AgentStreamPayloadType.TEXT_DELTA,
                Map.of("text", "he"),
                LocalDateTime.of(2026, 4, 8, 10, 0));

        assertThat(event.runId()).isEqualTo("run-1");
        assertThat(event.agentId()).isEqualTo("agent-main");
        assertThat(event.parentAgentId()).isEqualTo("agent-parent");
        assertThat(event.rootAgentId()).isEqualTo("agent-root");
        assertThat(event.eventType()).isEqualTo(AgentStreamEventType.MODEL_TEXT_DELTA);
        assertThat(event.payloadType()).isEqualTo(AgentStreamPayloadType.TEXT_DELTA);
    }

    @Test
    void shouldExposeStableModelStreamEnvelope() {
        ModelStreamEvent event = new ModelStreamEvent(
                ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                Map.of("fragment", "{\"city\":\"sha"),
                3L);

        assertThat(event.sequence()).isEqualTo(3L);
        assertThat(event.eventType()).isEqualTo(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA);
        assertThat(event.payloadType()).isEqualTo(ModelStreamPayloadType.STRUCTURED_JSON_DELTA);
    }

    @Test
    void shouldExposeStableUsageStreamEnvelope() {
        ModelStreamEvent event = new ModelStreamEvent(
                ModelStreamEventType.USAGE_UPDATED,
                ModelStreamPayloadType.USAGE,
                Map.of("promptTokens", 12, "completionTokens", 34),
                4L);

        assertThat(event.sequence()).isEqualTo(4L);
        assertThat(event.eventType()).isEqualTo(ModelStreamEventType.USAGE_UPDATED);
        assertThat(event.payloadType()).isEqualTo(ModelStreamPayloadType.USAGE);
        assertThat(event.payload()).isEqualTo(Map.of("promptTokens", 12, "completionTokens", 34));
    }

    @Test
    void shouldKeepListenerSignatureFocusedOnSingleEvent() {
        AgentStreamListener listener = event -> {
        };
        assertThat(listener).isNotNull();
    }

    @Test
    void shouldExposePhase3AgentLifecycleEventTypes() {
        assertThat(AgentStreamEventType.valueOf("AGENT_STARTED")).isEqualTo(AgentStreamEventType.AGENT_STARTED);
        assertThat(AgentStreamEventType.valueOf("AGENT_COMPLETED")).isEqualTo(AgentStreamEventType.AGENT_COMPLETED);
        assertThat(AgentStreamEventType.valueOf("AGENT_FAILED")).isEqualTo(AgentStreamEventType.AGENT_FAILED);
        assertThat(AgentStreamEventType.valueOf("AGENT_HANDOFF")).isEqualTo(AgentStreamEventType.AGENT_HANDOFF);
        assertThat(AgentStreamEventType.valueOf("AGENT_SPAWNED")).isEqualTo(AgentStreamEventType.AGENT_SPAWNED);
    }

    @Test
    void shouldExposeChildAgentExecutionRequestContract() {
        AgentChildExecutionRequest request = new AgentChildExecutionRequest(
                "worker-analysis",
                "summarize user intent",
                "worker",
                Map.of("temperature", 0));

        ChildAgentExecutor executor = (parentState, childRequest) -> null;

        assertThat(request.workflowId()).isEqualTo("worker-analysis");
        assertThat(request.input()).isEqualTo("summarize user intent");
        assertThat(request.agentRole()).isEqualTo("worker");
        assertThat(request.attributes()).containsEntry("temperature", 0);
        assertThat(executor).isNotNull();
    }

    @Test
    void shouldExposeRouterSpecialistChildExecutionMetadataKeys() {
        assertThat(AgentChildExecutionMetadataKeys.ROUTE_NODE_ID)
                .isEqualTo("quickAi.child.routeNodeId");
        assertThat(AgentChildExecutionMetadataKeys.ROUTE_KEY)
                .isEqualTo("quickAi.child.routeKey");
        assertThat(AgentChildExecutionMetadataKeys.SPECIALIST_KIND)
                .isEqualTo("quickAi.child.specialistKind");
    }
}
