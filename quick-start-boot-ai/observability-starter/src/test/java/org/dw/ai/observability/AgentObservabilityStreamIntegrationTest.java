package org.dw.ai.observability;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.core.stream.InMemoryAgentStreamBus;
import org.dw.ai.observability.autoconfigure.QuickAiObservabilityAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class AgentObservabilityStreamIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiObservabilityAutoConfiguration.class))
            .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
            .withBean(InMemoryAgentStreamBus.class, InMemoryAgentStreamBus::new);

    @Test
    void shouldConsumeAgentStreamEventsIntoMetrics() {
        this.contextRunner.run(context -> {
            InMemoryAgentStreamBus streamBus = context.getBean(InMemoryAgentStreamBus.class);
            SimpleMeterRegistry meterRegistry = context.getBean(SimpleMeterRegistry.class);
            LocalDateTime startedAt = LocalDateTime.of(2026, 4, 9, 18, 30, 0);

            streamBus.publish(streamEvent("evt-1", "stream-1", 1L, AgentStreamEventType.MODEL_STREAM_STARTED,
                    AgentStreamPayloadType.STATUS, "started", startedAt));
            streamBus.publish(streamEvent("evt-2", "stream-1", 2L, AgentStreamEventType.MODEL_USAGE_UPDATED,
                    AgentStreamPayloadType.USAGE, Map.of("promptTokens", 0, "completionTokens", 0), startedAt.plusNanos(1)));
            streamBus.publish(streamEvent("evt-3", "stream-1", 3L, AgentStreamEventType.MODEL_TEXT_DELTA,
                    AgentStreamPayloadType.TEXT_DELTA, Map.of("text", "hello"), startedAt.plusNanos(120_000_000)));
            streamBus.publish(streamEvent("evt-4", "stream-1", 4L, AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED,
                    AgentStreamPayloadType.TOOL_CALL_DELTA, Map.of("toolCallId", "tc-1"), startedAt.plusNanos(150_000_000)));
            streamBus.publish(streamEvent("evt-5", "stream-1", 5L, AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED,
                    AgentStreamPayloadType.TOOL_CALL_DELTA, Map.of("toolCallId", "tc-2"), startedAt.plusNanos(180_000_000)));
            streamBus.publish(streamEvent("evt-6", "stream-1", 6L, AgentStreamEventType.MODEL_USAGE_UPDATED,
                    AgentStreamPayloadType.USAGE, Map.of("promptTokens", 2, "completionTokens", 3), startedAt.plusNanos(200_000_000)));

            assertThat(meterRegistry.get("agent.stream.prompt.tokens.total").tag("workflow", "wf-1").counter().count()).isEqualTo(2.0d);
            assertThat(meterRegistry.get("agent.stream.completion.tokens.total").tag("workflow", "wf-1").counter().count()).isEqualTo(3.0d);
            assertThat(meterRegistry.get("agent.stream.tool.call.total").tag("workflow", "wf-1").counter().count()).isEqualTo(2.0d);

            Timer timer = meterRegistry.get("agent.stream.first.token.latency").tag("workflow", "wf-1").timer();
            assertThat(timer.count()).isEqualTo(1L);
            assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(120.0d);
        });
    }

    private AgentStreamEvent streamEvent(String eventId,
                                         String streamId,
                                         long sequence,
                                         AgentStreamEventType eventType,
                                         AgentStreamPayloadType payloadType,
                                         Object payload,
                                         LocalDateTime occurredAt) {
        return new AgentStreamEvent(
                eventId,
                "run-1",
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "node-1",
                streamId,
                null,
                sequence,
                eventType,
                payloadType,
                payload,
                occurredAt);
    }
}
