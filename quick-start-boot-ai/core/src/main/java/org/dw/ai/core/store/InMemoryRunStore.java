package org.dw.ai.core.store;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.port.RunStore;

/**
 * 内存版运行态存储，适合单测和最小工作流运行。
 */
public class InMemoryRunStore implements RunStore {

    private static final Comparator<AgentRunRelationRecord> RELATION_ORDER =
            Comparator.comparing(AgentRunRelationRecord::createdAt)
                    .thenComparing(AgentRunRelationRecord::childRunId);

    private final Map<String, AgentRunRecord> runRecordById = new ConcurrentHashMap<>();

    private final Map<String, List<AgentNodeExecutionRecord>> nodeExecutionByRunId = new ConcurrentHashMap<>();

    private final Map<String, List<AgentToolExecutionRecord>> toolExecutionByRunId = new ConcurrentHashMap<>();

    private final Map<String, List<AgentInterrupt>> interruptByRunId = new ConcurrentHashMap<>();

    private final Map<String, AgentRunRelationRecord> relationByChildRunId = new ConcurrentHashMap<>();

    private final Map<String, List<AgentRunRelationRecord>> relationByParentRunId = new ConcurrentHashMap<>();

    @Override
    public void createRun(AgentRunRecord runRecord) {
        this.runRecordById.put(runRecord.runId(), runRecord);
    }

    @Override
    public void updateRun(AgentRunRecord runRecord) {
        this.runRecordById.put(runRecord.runId(), runRecord);
    }

    @Override
    public void saveNodeExecution(AgentNodeExecutionRecord record) {
        this.nodeExecutionByRunId.computeIfAbsent(record.runId(), key -> new CopyOnWriteArrayList<>()).add(record);
    }

    @Override
    public void saveToolExecution(AgentToolExecutionRecord record) {
        this.toolExecutionByRunId.computeIfAbsent(record.runId(), key -> new CopyOnWriteArrayList<>()).add(record);
    }

    @Override
    public void saveInterrupt(AgentInterrupt interrupt) {
        this.interruptByRunId.computeIfAbsent(interrupt.runId(), key -> new CopyOnWriteArrayList<>()).add(interrupt);
    }

    @Override
    public Optional<AgentRunRecord> findRun(String runId) {
        return Optional.ofNullable(this.runRecordById.get(runId));
    }

    @Override
    public synchronized void saveRunRelation(AgentRunRelationRecord relationRecord) {
        AgentRunRelationRecord previousRecord = this.relationByChildRunId.put(relationRecord.childRunId(), relationRecord);
        if (previousRecord != null) {
            List<AgentRunRelationRecord> previousRelations = this.relationByParentRunId.get(previousRecord.parentRunId());
            if (previousRelations != null) {
                // childRunId 全局唯一，更新关系时要先从旧父节点索引中移除，避免脏数据残留。
                previousRelations.removeIf(record -> record.childRunId().equals(previousRecord.childRunId()));
            }
        }
        List<AgentRunRelationRecord> currentRelations = this.relationByParentRunId.computeIfAbsent(
                relationRecord.parentRunId(), key -> new CopyOnWriteArrayList<>());
        currentRelations.removeIf(record -> record.childRunId().equals(relationRecord.childRunId()));
        currentRelations.add(relationRecord);
    }

    @Override
    public Optional<AgentRunRelationRecord> findRunRelation(String runId) {
        return Optional.ofNullable(this.relationByChildRunId.get(runId));
    }

    @Override
    public List<AgentRunRelationRecord> findChildRunRelations(String parentRunId) {
        return this.relationByParentRunId.getOrDefault(parentRunId, List.of()).stream()
                .sorted(RELATION_ORDER)
                .toList();
    }

}
