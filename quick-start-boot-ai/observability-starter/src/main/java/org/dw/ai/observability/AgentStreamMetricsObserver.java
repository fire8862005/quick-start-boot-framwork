package org.dw.ai.observability;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.port.AgentStreamListener;

/**
 * 基于统一流事件的指标观察器。
 */
public class AgentStreamMetricsObserver implements AgentStreamListener {

    private final MeterRegistry meterRegistry;

    private final Map<String, Long> promptTokensByStreamId = new ConcurrentHashMap<>();

    private final Map<String, Long> completionTokensByStreamId = new ConcurrentHashMap<>();

    private final Map<String, LocalDateTime> streamStartedAtByStreamId = new ConcurrentHashMap<>();

    private final Set<String> firstResponseObservedStreams = ConcurrentHashMap.newKeySet();

    public AgentStreamMetricsObserver(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onEvent(AgentStreamEvent event) {
        if (event == null || event.eventType() == null) {
            return;
        }
        String workflowId = event.workflowId() == null || event.workflowId().isBlank() ? "none" : event.workflowId();
        if (event.eventType() == AgentStreamEventType.MODEL_STREAM_STARTED && event.streamId() != null) {
            this.streamStartedAtByStreamId.put(event.streamId(), event.occurredAt());
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_STREAM_COMPLETED) {
            cleanupStreamState(event.streamId());
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_USAGE_UPDATED) {
            recordUsage(event, workflowId);
        }
        if (event.eventType() == AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED) {
            this.meterRegistry.counter("agent.stream.tool.call.total", "workflow", workflowId).increment();
        }
        recordFirstTokenLatencyIfNeeded(event, workflowId);
    }

    private void recordUsage(AgentStreamEvent event, String workflowId) {
        if (!(event.payload() instanceof Map<?, ?> payload)) {
            return;
        }
        long promptTokens = toLong(payload.get("promptTokens"));
        long completionTokens = toLong(payload.get("completionTokens"));
        long promptDelta = promptTokens;
        long completionDelta = completionTokens;
        if (event.streamId() != null) {
            promptDelta = promptTokens - this.promptTokensByStreamId.getOrDefault(event.streamId(), 0L);
            completionDelta = completionTokens - this.completionTokensByStreamId.getOrDefault(event.streamId(), 0L);
            this.promptTokensByStreamId.put(event.streamId(), promptTokens);
            this.completionTokensByStreamId.put(event.streamId(), completionTokens);
        }
        if (promptDelta > 0) {
            this.meterRegistry.counter("agent.stream.prompt.tokens.total", "workflow", workflowId).increment(promptDelta);
        }
        if (completionDelta > 0) {
            this.meterRegistry.counter("agent.stream.completion.tokens.total", "workflow", workflowId).increment(completionDelta);
        }
    }

    private void recordFirstTokenLatencyIfNeeded(AgentStreamEvent event, String workflowId) {
        if (event.streamId() == null || !isFirstResponseEvent(event.eventType())) {
            return;
        }
        if (!this.firstResponseObservedStreams.add(event.streamId())) {
            return;
        }
        LocalDateTime startedAt = this.streamStartedAtByStreamId.remove(event.streamId());
        if (startedAt == null || event.occurredAt() == null) {
            return;
        }
        long latencyMillis = Duration.between(startedAt, event.occurredAt()).toMillis();
        if (latencyMillis < 0) {
            return;
        }
        this.meterRegistry.timer("agent.stream.first.token.latency", "workflow", workflowId)
                .record(latencyMillis, TimeUnit.MILLISECONDS);
    }

    private boolean isFirstResponseEvent(AgentStreamEventType eventType) {
        return eventType == AgentStreamEventType.MODEL_TEXT_DELTA
                || eventType == AgentStreamEventType.MODEL_REASONING_DELTA
                || eventType == AgentStreamEventType.MODEL_TOOL_CALL_STARTED
                || eventType == AgentStreamEventType.MODEL_TOOL_CALL_NAME_DELTA
                || eventType == AgentStreamEventType.MODEL_TOOL_CALL_ARGUMENTS_DELTA
                || eventType == AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED;
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }

    private void cleanupStreamState(String streamId) {
        if (streamId == null) {
            return;
        }
        this.promptTokensByStreamId.remove(streamId);
        this.completionTokensByStreamId.remove(streamId);
        this.streamStartedAtByStreamId.remove(streamId);
        this.firstResponseObservedStreams.remove(streamId);
    }
}
