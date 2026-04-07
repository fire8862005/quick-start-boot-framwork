package org.dw.ai.api.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * 工作流共享状态。
 */
@Getter
@Setter
public class AgentState {

    private String runId;

    private String workflowId;

    private String ownerId;

    private String sessionId;

    private String inputText;

    private String outputText;

    private String errorMessage;

    private String currentNodeId;

    private String systemPrompt;

    /**
     * checkpoint 递增序号，保证跨进程恢复后仍能稳定选出最新快照。
     */
    private long checkpointSequence;

    /**
     * 工具循环已进入到第几轮。
     * <p>
     * 当工具执行过程中发生审批或其他中断时，需要把当前轮次一起持久化，
     * 恢复后才能继续原来的 loop，而不是重新从第一轮开始跑。
     */
    private int toolLoopIteration;

    /**
     * 当前尚未完成的工具调用列表。
     * <p>
     * 这个列表主要用于“工具审批后继续执行”场景：模型已经给出了 tool calls，
     * 但工具还没真正执行完成，所以恢复时要直接接着跑这些 tool calls。
     */
    private final List<AgentToolCallRequest> pendingToolCalls = new ArrayList<>();

    /**
     * 当前是否处于恢复态。
     * <p>
     * 一旦进入恢复态，框架会根据“中断前已成功的节点访问次数”做有界回放，
     * 避免同一个 LiteFlow 组件在一条链路中重复出现时被过度跳过。
     */
    private boolean resuming;

    private ApprovalRequest pendingApproval;

    private ResumeCommand resumeCommand;

    private final List<AgentMessage> messages = new ArrayList<>();

    private final List<AgentMemoryRecord> retrievedMemories = new ArrayList<>();

    private final List<AgentToolCallResult> toolResults = new ArrayList<>();

    /**
     * 当前 run 已成功完成的节点访问次数。
     * <p>
     * key 是组件 id，value 是该组件在本次 run 中已经成功执行过多少次。
     * 之所以不用简单集合，是为了支持同一个组件在一条链路中出现多次的场景。
     */
    private final Map<String, Integer> completedNodeVisitCounts = new LinkedHashMap<>();

    /**
     * 当前恢复过程的“历史完成次数快照”。
     * <p>
     * 恢复开始时会把 {@link #completedNodeVisitCounts} 复制一份到这里，
     * 后续回放阶段只根据这份快照决定是否跳过，避免恢复过程中新增的成功记录反向影响后续节点。
     */
    private final Map<String, Integer> resumeSnapshotCompletedNodeVisitCounts = new LinkedHashMap<>();

    /**
     * 当前恢复过程中已经消费掉多少个“历史成功访问”。
     * <p>
     * key 是组件 id，value 是当前已经跳过了多少次历史访问，用于精确区分重复组件的第 N 次出现。
     */
    private final Map<String, Integer> replayedHistoricalNodeVisitCounts = new LinkedHashMap<>();

    /**
     * IF 组件的历史路由结果，按执行顺序保存。
     */
    private final Map<String, List<Boolean>> ifRouteHistory = new LinkedHashMap<>();

    /**
     * SWITCH 组件的历史路由结果，按执行顺序保存。
     */
    private final Map<String, List<String>> switchRouteHistory = new LinkedHashMap<>();

    private final Map<String, Object> attributes = new LinkedHashMap<>();

    /**
     * 使用通用属性键设置属性。
     *
     * @param key 属性键
     * @param value 属性值
     * @param <T> 值类型
     */
    public <T> void putAttribute(AttributeKey<T> key, T value) {
        this.attributes.put(key.name(), value);
    }

    /**
     * 使用通用属性键读取属性。
     *
     * @param key 属性键
     * @param <T> 值类型
     * @return 属性值
     */
    public <T> T getAttribute(AttributeKey<T> key) {
        return key.cast(this.attributes.get(key.name()));
    }

    /**
     * 使用通用属性键移除属性。
     *
     * @param key 属性键
     * @param <T> 值类型
     */
    public <T> void removeAttribute(AttributeKey<T> key) {
        this.attributes.remove(key.name());
    }

    /**
     * 替换当前挂起的 tool calls。
     *
     * @param toolCalls 最新挂起 tool calls
     */
    public void replacePendingToolCalls(List<AgentToolCallRequest> toolCalls) {
        this.pendingToolCalls.clear();
        if (toolCalls != null && !toolCalls.isEmpty()) {
            this.pendingToolCalls.addAll(toolCalls);
        }
    }

    /**
     * 清空当前挂起的 tool calls。
     */
    public void clearPendingToolCalls() {
        this.pendingToolCalls.clear();
    }

    /**
     * 准备进入一次新的恢复回放。
     *
     * <p>
     * 每次根据最新 checkpoint 恢复时，都需要重新截取一份“历史完成次数快照”，
     * 后续同一轮恢复只以这份快照作为跳过依据。
     */
    public synchronized void beginResumeReplay() {
        this.resuming = true;
        this.resumeSnapshotCompletedNodeVisitCounts.clear();
        this.resumeSnapshotCompletedNodeVisitCounts.putAll(this.completedNodeVisitCounts);
        this.replayedHistoricalNodeVisitCounts.clear();
    }

    /**
     * 尝试消费一个“历史成功访问”。
     *
     * @param nodeId 当前节点 id
     * @return >= 0 表示命中了历史访问并返回其顺序索引；-1 表示当前不应跳过
     */
    public synchronized int tryConsumeHistoricalNodeVisit(String nodeId) {
        if (!this.resuming || nodeId == null || nodeId.isBlank()) {
            return -1;
        }
        int historicalCount = this.resumeSnapshotCompletedNodeVisitCounts.getOrDefault(nodeId, 0);
        int replayedCount = this.replayedHistoricalNodeVisitCounts.getOrDefault(nodeId, 0);
        if (replayedCount >= historicalCount) {
            return -1;
        }
        this.replayedHistoricalNodeVisitCounts.put(nodeId, replayedCount + 1);
        return replayedCount;
    }

    /**
     * 记录一个已经成功执行过的节点。
     *
     * @param nodeId 节点 id
     */
    public synchronized void markNodeCompleted(String nodeId) {
        if (nodeId == null || nodeId.isBlank()) {
            return;
        }
        this.completedNodeVisitCounts.merge(nodeId, 1, Integer::sum);
    }

    /**
     * 记录一次 IF 节点路由结果。
     *
     * @param nodeId 节点 id
     * @param route 路由结果
     */
    public synchronized void recordIfRoute(String nodeId, boolean route) {
        this.ifRouteHistory.computeIfAbsent(nodeId, key -> new ArrayList<>()).add(route);
    }

    /**
     * 按执行顺序读取某次 IF 路由结果。
     *
     * @param nodeId 节点 id
     * @param occurrenceIndex 第几次执行，从 0 开始
     * @return 对应路由结果，不存在时返回 null
     */
    public synchronized Boolean getRecordedIfRoute(String nodeId, int occurrenceIndex) {
        List<Boolean> history = this.ifRouteHistory.get(nodeId);
        if (history == null || occurrenceIndex < 0 || occurrenceIndex >= history.size()) {
            return null;
        }
        return history.get(occurrenceIndex);
    }

    /**
     * 记录一次 SWITCH 节点路由结果。
     *
     * @param nodeId 节点 id
     * @param route 路由结果
     */
    public synchronized void recordSwitchRoute(String nodeId, String route) {
        this.switchRouteHistory.computeIfAbsent(nodeId, key -> new ArrayList<>()).add(route);
    }

    /**
     * 按执行顺序读取某次 SWITCH 路由结果。
     *
     * @param nodeId 节点 id
     * @param occurrenceIndex 第几次执行，从 0 开始
     * @return 对应分支结果，不存在时返回 null
     */
    public synchronized String getRecordedSwitchRoute(String nodeId, int occurrenceIndex) {
        List<String> history = this.switchRouteHistory.get(nodeId);
        if (history == null || occurrenceIndex < 0 || occurrenceIndex >= history.size()) {
            return null;
        }
        return history.get(occurrenceIndex);
    }

}
