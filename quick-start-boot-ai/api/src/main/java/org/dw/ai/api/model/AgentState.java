package org.dw.ai.api.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import lombok.Getter;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * 工作流共享状态。
 */
@Getter
public class AgentState {

    private volatile String runId;

    private volatile String workflowId;

    private volatile String ownerId;

    private volatile String sessionId;

    private volatile String inputText;

    private volatile String outputText;

    private volatile String errorMessage;

    private volatile String currentNodeId;

    private volatile String systemPrompt;

    /**
     * checkpoint 递增序号，保证跨进程恢复后仍能稳定选出最新快照。
     */
    private volatile long checkpointSequence;

    /**
     * 工具循环已进入到第几轮。
     * <p>
     * 当工具执行过程中发生审批或其他中断时，需要把当前轮次一起持久化，
     * 恢复后才能继续原来的 loop，而不是重新从第一轮开始跑。
     */
    private volatile int toolLoopIteration;

    /**
     * 当前尚未完成的工具调用列表。
     * <p>
     * 这个列表主要用于“工具审批后继续执行”场景：模型已经给出了 tool calls，
     * 但工具还没真正执行完成，所以恢复时要直接接着跑这些 tool calls。
     */
    private final List<AgentToolCallRequest> pendingToolCalls = new CopyOnWriteArrayList<>();

    /**
     * 当前是否处于恢复态。
     * <p>
     * 一旦进入恢复态，框架会根据“中断前已成功的节点访问次数”做有界回放，
     * 避免同一个 LiteFlow 组件在一条链路中重复出现时被过度跳过。
     */
    private volatile boolean resuming;

    private volatile ApprovalRequest pendingApproval;

    private volatile ResumeCommand resumeCommand;

    private final List<AgentMessage> messages = new CopyOnWriteArrayList<>();

    private final List<AgentMemoryRecord> retrievedMemories = new CopyOnWriteArrayList<>();

    private final List<AgentToolCallResult> toolResults = new CopyOnWriteArrayList<>();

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

    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    /**
     * 绑定本次运行的基础上下文。
     *
     * <p>
     * 这些字段属于一条 run 的基础身份信息，通常只会在“首次创建运行态”
     * 或“从 checkpoint 还原运行态”时整体写入一次，业务执行过程中不应反复零散修改。
     *
     * @param runId 运行 id
     * @param workflowId 工作流 id
     * @param ownerId 所属人
     * @param sessionId 会话 id
     * @param inputText 用户输入
     */
    public void bindRunContext(String runId,
                               String workflowId,
                               String ownerId,
                               String sessionId,
                               String inputText) {
        this.runId = runId;
        this.workflowId = workflowId;
        this.ownerId = ownerId;
        this.sessionId = sessionId;
        this.inputText = inputText;
    }

    /**
     * 更新当前所处节点。
     *
     * @param currentNodeId 当前节点 id
     */
    public void moveToNode(String currentNodeId) {
        this.currentNodeId = currentNodeId;
    }

    /**
     * 更新最终输出文本。
     *
     * @param outputText 输出文本
     */
    public void updateOutputText(String outputText) {
        this.outputText = outputText;
    }

    /**
     * 更新错误信息。
     *
     * @param errorMessage 错误信息
     */
    public void updateErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    /**
     * 缓存当前回合解析后的系统提示词。
     *
     * @param systemPrompt 系统提示词
     */
    public void cacheSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    /**
     * 从快照恢复 checkpoint 序号。
     *
     * @param checkpointSequence checkpoint 序号
     */
    public void restoreCheckpointSequence(long checkpointSequence) {
        this.checkpointSequence = checkpointSequence;
    }

    /**
     * 递增并返回新的 checkpoint 序号。
     *
     * @return 新的 checkpoint 序号
     */
    public synchronized long advanceCheckpointSequence() {
        this.checkpointSequence++;
        return this.checkpointSequence;
    }

    /**
     * 恢复或更新当前工具循环轮次。
     *
     * @param toolLoopIteration 工具循环轮次
     */
    public void updateToolLoopIteration(int toolLoopIteration) {
        this.toolLoopIteration = toolLoopIteration;
    }

    /**
     * 清空工具循环轮次。
     */
    public void resetToolLoopIteration() {
        this.toolLoopIteration = 0;
    }

    /**
     * 记录待处理审批请求。
     *
     * @param pendingApproval 审批请求
     */
    public void awaitApproval(ApprovalRequest pendingApproval) {
        this.pendingApproval = pendingApproval;
    }

    /**
     * 清理当前待审批状态。
     */
    public void clearPendingApproval() {
        this.pendingApproval = null;
    }

    /**
     * 挂载恢复命令。
     *
     * @param resumeCommand 恢复命令
     */
    public void attachResumeCommand(ResumeCommand resumeCommand) {
        this.resumeCommand = resumeCommand;
    }

    /**
     * 清理恢复命令。
     */
    public void clearResumeCommand() {
        this.resumeCommand = null;
    }

    /**
     * 使用通用属性键设置属性。
     *
     * @param key 属性键
     * @param value 属性值
     * @param <T> 值类型
     */
    public <T> void putAttribute(AttributeKey<T> key, T value) {
        if (value == null) {
            this.attributes.remove(key.name());
            return;
        }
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
     * 当前是否还有待执行的工具调用。
     *
     * @return true 表示存在挂起工具
     */
    public boolean hasPendingToolCalls() {
        return !this.pendingToolCalls.isEmpty();
    }

    /**
     * 获取挂起工具调用的只读快照。
     *
     * @return 当前挂起工具调用列表快照
     */
    public List<AgentToolCallRequest> snapshotPendingToolCalls() {
        return List.copyOf(this.pendingToolCalls);
    }

    /**
     * 追加一条消息。
     *
     * @param message 消息内容
     */
    public void appendMessage(AgentMessage message) {
        if (message != null) {
            this.messages.add(message);
        }
    }

    /**
     * 替换当前消息列表。
     *
     * @param messages 最新消息列表
     */
    public void replaceMessages(List<AgentMessage> messages) {
        this.messages.clear();
        if (messages != null && !messages.isEmpty()) {
            this.messages.addAll(messages);
        }
    }

    /**
     * 获取消息列表快照。
     *
     * @return 当前消息快照
     */
    public List<AgentMessage> snapshotMessages() {
        return List.copyOf(this.messages);
    }

    /**
     * 当前消息数量。
     *
     * @return 消息数量
     */
    public int messageCount() {
        return this.messages.size();
    }

    /**
     * 替换长期记忆检索结果。
     *
     * @param memories 最新检索结果
     */
    public void replaceRetrievedMemories(List<AgentMemoryRecord> memories) {
        this.retrievedMemories.clear();
        if (memories != null && !memories.isEmpty()) {
            this.retrievedMemories.addAll(memories);
        }
    }

    /**
     * 当前是否存在长期记忆命中结果。
     *
     * @return true 表示存在检索结果
     */
    public boolean hasRetrievedMemories() {
        return !this.retrievedMemories.isEmpty();
    }

    /**
     * 获取长期记忆命中结果快照。
     *
     * @return 长期记忆快照
     */
    public List<AgentMemoryRecord> snapshotRetrievedMemories() {
        return List.copyOf(this.retrievedMemories);
    }

    /**
     * 追加一次工具执行结果。
     *
     * @param result 工具执行结果
     */
    public void appendToolResult(AgentToolCallResult result) {
        if (result != null) {
            this.toolResults.add(result);
        }
    }

    /**
     * 替换工具执行结果列表。
     *
     * @param toolResults 最新工具执行结果
     */
    public void replaceToolResults(List<AgentToolCallResult> toolResults) {
        this.toolResults.clear();
        if (toolResults != null && !toolResults.isEmpty()) {
            this.toolResults.addAll(toolResults);
        }
    }

    /**
     * 获取工具执行结果快照。
     *
     * @return 工具执行结果快照
     */
    public List<AgentToolCallResult> snapshotToolResults() {
        return List.copyOf(this.toolResults);
    }

    /**
     * 获取属性快照，便于做只读观测或持久化排查。
     *
     * @return 属性快照
     */
    public Map<String, Object> snapshotAttributes() {
        return Map.copyOf(this.attributes);
    }

    /**
     * 替换整个 attributes 快照。
     *
     * @param attributes 最新属性快照
     */
    public void replaceAttributes(Map<String, Object> attributes) {
        this.attributes.clear();
        if (attributes != null && !attributes.isEmpty()) {
            this.attributes.putAll(attributes);
        }
    }

    /**
     * 获取已成功节点访问次数快照。
     *
     * @return 节点完成次数快照
     */
    public synchronized Map<String, Integer> snapshotCompletedNodeVisitCounts() {
        return Map.copyOf(this.completedNodeVisitCounts);
    }

    /**
     * 替换已成功节点访问次数快照。
     *
     * @param visitCounts 节点完成次数
     */
    public synchronized void replaceCompletedNodeVisitCounts(Map<String, Integer> visitCounts) {
        this.completedNodeVisitCounts.clear();
        if (visitCounts != null && !visitCounts.isEmpty()) {
            this.completedNodeVisitCounts.putAll(visitCounts);
        }
    }

    /**
     * 获取 IF 路由历史快照。
     *
     * @return IF 路由历史
     */
    public synchronized Map<String, List<Boolean>> snapshotIfRouteHistory() {
        Map<String, List<Boolean>> snapshot = new LinkedHashMap<>();
        this.ifRouteHistory.forEach((key, value) -> snapshot.put(key, List.copyOf(value)));
        return Map.copyOf(snapshot);
    }

    /**
     * 替换 IF 路由历史。
     *
     * @param history IF 路由历史
     */
    public synchronized void replaceIfRouteHistory(Map<String, List<Boolean>> history) {
        this.ifRouteHistory.clear();
        if (history == null || history.isEmpty()) {
            return;
        }
        history.forEach((key, value) -> this.ifRouteHistory.put(key,
                new CopyOnWriteArrayList<>(value == null ? List.of() : value)));
    }

    /**
     * 获取 SWITCH 路由历史快照。
     *
     * @return SWITCH 路由历史
     */
    public synchronized Map<String, List<String>> snapshotSwitchRouteHistory() {
        Map<String, List<String>> snapshot = new LinkedHashMap<>();
        this.switchRouteHistory.forEach((key, value) -> snapshot.put(key, List.copyOf(value)));
        return Map.copyOf(snapshot);
    }

    /**
     * 替换 SWITCH 路由历史。
     *
     * @param history SWITCH 路由历史
     */
    public synchronized void replaceSwitchRouteHistory(Map<String, List<String>> history) {
        this.switchRouteHistory.clear();
        if (history == null || history.isEmpty()) {
            return;
        }
        history.forEach((key, value) -> this.switchRouteHistory.put(key,
                new CopyOnWriteArrayList<>(value == null ? List.of() : value)));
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
        this.ifRouteHistory.computeIfAbsent(nodeId, key -> new CopyOnWriteArrayList<>()).add(route);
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
        this.switchRouteHistory.computeIfAbsent(nodeId, key -> new CopyOnWriteArrayList<>()).add(route);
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
