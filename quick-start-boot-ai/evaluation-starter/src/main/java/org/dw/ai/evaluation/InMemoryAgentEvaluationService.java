package org.dw.ai.evaluation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import java.util.Set;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;

/**
 * 基于内存的轻量评测实现。
 */
public class InMemoryAgentEvaluationService implements AgentEvaluationService, AgentEventListener, AgentStreamListener {

    private final Map<String, Boolean> runSeen = new ConcurrentHashMap<>();

    private final Map<String, String> latestStatusByRunId = new ConcurrentHashMap<>();

    private final AtomicLong toolExecutedCount = new AtomicLong();

    private final AtomicLong memoryHitCount = new AtomicLong();

    private final ConcurrentLinkedDeque<AgentPromptTraceRecord> promptTraceRecords = new ConcurrentLinkedDeque<>();

    private final AtomicInteger promptTraceCount = new AtomicInteger();

    private final AtomicLong tokenCount = new AtomicLong();

    private final AtomicLong toolCallCount = new AtomicLong();

    private final AtomicLong firstTokenLatencyMillis = new AtomicLong();

    private final AtomicLong firstTokenLatencySamples = new AtomicLong();

    private final Map<String, Long> totalTokensByStreamId = new ConcurrentHashMap<>();

    private final Map<String, LocalDateTime> streamStartedAtByStreamId = new ConcurrentHashMap<>();

    private final Set<String> firstResponseObservedStreams = ConcurrentHashMap.newKeySet();

    private final int maxPromptTraces;

    public InMemoryAgentEvaluationService() {
        this(1000);
    }

    public InMemoryAgentEvaluationService(int maxPromptTraces) {
        this.maxPromptTraces = Math.max(1, maxPromptTraces);
    }

    @Override
    public void onEvent(AgentEvent event) {
        if ("agent.run.created".equals(event.name())) {
            this.runSeen.put(event.runId(), Boolean.TRUE);
        }
        if ("agent.run.status".equals(event.name())) {
            Object status = event.attributes().get("status");
            if (status != null) {
                this.latestStatusByRunId.put(event.runId(), String.valueOf(status));
            }
        }
        if ("agent.tool.executed".equals(event.name())) {
            this.toolExecutedCount.incrementAndGet();
        }
        if ("agent.memory.hit".equals(event.name())) {
            Object hitCount = event.attributes().get("hitCount");
            if (hitCount instanceof Number number) {
                this.memoryHitCount.addAndGet(number.longValue());
            }
        }
        if ("agent.model.invoke".equals(event.name())) {
            Object messageCount = event.attributes().get("messageCount");
            Object toolCount = event.attributes().get("toolCount");
            Object systemPrompt = event.attributes().get("systemPrompt");
            this.promptTraceRecords.addLast(new AgentPromptTraceRecord(
                    event.runId(),
                    event.workflowId(),
                    event.nodeId(),
                    systemPrompt == null ? null : String.valueOf(systemPrompt),
                    messageCount instanceof Number number ? number.intValue() : 0,
                    toolCount instanceof Number number ? number.intValue() : 0,
                    event.occurredAt()));
            int current = this.promptTraceCount.incrementAndGet();
            while (current > this.maxPromptTraces) {
                AgentPromptTraceRecord removed = this.promptTraceRecords.pollFirst();
                if (removed == null) {
                    this.promptTraceCount.compareAndSet(current, 0);
                    break;
                }
                current = this.promptTraceCount.decrementAndGet();
            }
        }
    }

    @Override
    public void onEvent(AgentStreamEvent event) {
        if (event == null || event.eventType() == null) {
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_STREAM_STARTED && event.streamId() != null) {
            this.streamStartedAtByStreamId.put(event.streamId(), event.occurredAt());
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_STREAM_COMPLETED) {
            cleanupStreamState(event.streamId());
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_USAGE_UPDATED) {
            accumulateUsage(event);
        }
        if (event.eventType() == AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED) {
            this.toolCallCount.incrementAndGet();
        }
        recordFirstTokenLatency(event);
    }

    @Override
    public AgentEvaluationSummary summary() {
        long totalRuns = this.runSeen.size();
        long completedRuns = this.latestStatusByRunId.values().stream().filter("COMPLETED"::equals).count();
        long failedRuns = this.latestStatusByRunId.values().stream().filter("FAILED"::equals).count();
        long interruptedRuns = this.latestStatusByRunId.values().stream()
                .filter(status -> "INTERRUPTED".equals(status) || "WAITING_APPROVAL".equals(status))
                .count();
        return new AgentEvaluationSummary(
                totalRuns,
                completedRuns,
                failedRuns,
                interruptedRuns,
                this.toolExecutedCount.get(),
                this.memoryHitCount.get(),
                this.tokenCount.get(),
                this.toolCallCount.get(),
                averageFirstTokenLatencyMillis());
    }

    @Override
    public List<AgentPromptTraceRecord> promptTraces() {
        return List.copyOf(this.promptTraceRecords);
    }

    @Override
    public List<AgentPromptTraceRecord> promptTraces(String runId) {
        List<AgentPromptTraceRecord> result = new ArrayList<>();
        for (AgentPromptTraceRecord promptTraceRecord : this.promptTraceRecords) {
            if (promptTraceRecord.runId().equals(runId)) {
                result.add(promptTraceRecord);
            }
        }
        return result;
    }

    private void accumulateUsage(AgentStreamEvent event) {
        if (!(event.payload() instanceof Map<?, ?> payload)) {
            return;
        }
        long promptTokens = toLong(payload.get("promptTokens"));
        long completionTokens = toLong(payload.get("completionTokens"));
        long totalTokens = promptTokens + completionTokens;
        if (event.streamId() == null) {
            this.tokenCount.addAndGet(totalTokens);
            return;
        }
        long previous = this.totalTokensByStreamId.getOrDefault(event.streamId(), 0L);
        if (totalTokens > previous) {
            this.tokenCount.addAndGet(totalTokens - previous);
        }
        this.totalTokensByStreamId.put(event.streamId(), totalTokens);
    }

    private void recordFirstTokenLatency(AgentStreamEvent event) {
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
        this.firstTokenLatencyMillis.addAndGet(latencyMillis);
        this.firstTokenLatencySamples.incrementAndGet();
    }

    private long averageFirstTokenLatencyMillis() {
        long samples = this.firstTokenLatencySamples.get();
        if (samples <= 0) {
            return 0L;
        }
        return this.firstTokenLatencyMillis.get() / samples;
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
        this.totalTokensByStreamId.remove(streamId);
        this.streamStartedAtByStreamId.remove(streamId);
        this.firstResponseObservedStreams.remove(streamId);
    }

}
