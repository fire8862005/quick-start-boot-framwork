package org.dw.ai.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;

/**
 * 基于内存的轻量评测实现。
 */
public class InMemoryAgentEvaluationService implements AgentEvaluationService, AgentEventListener {

    private final Map<String, Boolean> runSeen = new ConcurrentHashMap<>();

    private final Map<String, String> latestStatusByRunId = new ConcurrentHashMap<>();

    private final AtomicLong toolExecutedCount = new AtomicLong();

    private final AtomicLong memoryHitCount = new AtomicLong();

    private final ConcurrentLinkedDeque<AgentPromptTraceRecord> promptTraceRecords = new ConcurrentLinkedDeque<>();

    private final AtomicInteger promptTraceCount = new AtomicInteger();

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
            else if (hitCount != null) {
                this.memoryHitCount.addAndGet(Long.parseLong(String.valueOf(hitCount)));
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
                this.memoryHitCount.get());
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

}
