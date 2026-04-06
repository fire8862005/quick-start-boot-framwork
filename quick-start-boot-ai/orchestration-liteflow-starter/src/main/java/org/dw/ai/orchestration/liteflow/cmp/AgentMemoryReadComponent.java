package org.dw.ai.orchestration.liteflow.cmp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置长期记忆读取组件。
 */
@LiteflowComponent("agentMemoryReadCmp")
public class AgentMemoryReadComponent extends AbstractAgentNodeComponent {

    @Autowired
    private AgentMemoryStore agentMemoryStore;

    @Autowired
    private AgentExecutionOptions agentExecutionOptions;

    @Autowired
    private AgentObserver agentObserver;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState state = flowContext.getState();
        if (state.getInputText() == null || state.getInputText().isBlank()) {
            observeMemoryHit(state, 0, 0);
            return;
        }
        state.getRetrievedMemories().clear();
        List<AgentMemoryRecord> retrieved = new ArrayList<>(this.agentMemoryStore.search(new AgentMemoryQuery(
                state.getOwnerId(),
                state.getSessionId(),
                state.getInputText(),
                this.agentExecutionOptions.memoryTopK())));
        if (retrieved.stream().noneMatch(this::isPreferenceMemory)) {
            retrieved.addAll(loadPreferenceFallbackMemories(state));
        }
        List<AgentMemoryRecord> deduplicated = limitTopK(deduplicate(retrieved));
        state.getRetrievedMemories().addAll(deduplicated);
        observeMemoryHit(state, deduplicated.size(), countPreferenceMemories(deduplicated));
    }

    private List<AgentMemoryRecord> loadPreferenceFallbackMemories(AgentState state) {
        return this.agentMemoryStore.search(new AgentMemoryQuery(
                state.getOwnerId(),
                state.getSessionId(),
                "用户偏好 回答风格 回复风格 输出风格 简洁 简短",
                Math.max(3, this.agentExecutionOptions.memoryTopK())))
                .stream()
                .filter(this::isPreferenceMemory)
                .toList();
    }

    private List<AgentMemoryRecord> deduplicate(List<AgentMemoryRecord> records) {
        Map<String, AgentMemoryRecord> ordered = new LinkedHashMap<>();
        for (AgentMemoryRecord record : records) {
            String key = record.id() != null && !record.id().isBlank()
                    ? record.id()
                    : record.memoryType() + "::" + record.content();
            ordered.putIfAbsent(key, record);
        }
        return List.copyOf(ordered.values());
    }

    private List<AgentMemoryRecord> limitTopK(List<AgentMemoryRecord> records) {
        int topK = Math.max(1, this.agentExecutionOptions.memoryTopK());
        if (records.size() <= topK) {
            return records;
        }
        List<AgentMemoryRecord> limited = new ArrayList<>(records.subList(0, topK));
        if (limited.stream().noneMatch(this::isPreferenceMemory)) {
            AgentMemoryRecord preferenceFallback = records.stream()
                    .filter(this::isPreferenceMemory)
                    .findFirst()
                    .orElse(null);
            if (preferenceFallback != null) {
                limited.set(limited.size() - 1, preferenceFallback);
            }
        }
        return List.copyOf(deduplicate(limited));
    }

    private boolean isPreferenceMemory(AgentMemoryRecord record) {
        return record != null && "preference".equalsIgnoreCase(record.memoryType());
    }

    private int countPreferenceMemories(List<AgentMemoryRecord> records) {
        return (int) records.stream().filter(this::isPreferenceMemory).count();
    }

    private void observeMemoryHit(AgentState state, int hitCount, int preferenceCount) {
        this.agentObserver.observe(new AgentEvent("agent.memory.hit", state.getRunId(), state.getWorkflowId(),
                state.getCurrentNodeId(), LocalDateTime.now(),
                Map.of("hitCount", hitCount, "preferenceCount", preferenceCount)));
    }

}
