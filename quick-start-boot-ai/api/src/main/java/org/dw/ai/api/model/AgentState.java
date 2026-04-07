package org.dw.ai.api.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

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
     * LiteFlow 恢复时会重新进入整条 chain，因此需要根据历史成功节点集合跳过已完成节点，
     * 避免并行分支、子链路中的业务副作用被重复执行。
     */
    private boolean resuming;

    private ApprovalRequest pendingApproval;

    private ResumeCommand resumeCommand;

    private final List<AgentMessage> messages = new ArrayList<>();

    private final List<AgentMemoryRecord> retrievedMemories = new ArrayList<>();

    private final List<AgentToolCallResult> toolResults = new ArrayList<>();

    /**
     * 当前 run 已经成功执行过的节点集合。
     * <p>
     * 该集合会随着 checkpoint 一起持久化，恢复时用于判断哪些节点应该直接跳过。
     */
    private final List<String> completedNodeIds = new CopyOnWriteArrayList<>();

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
     * 判断当前节点在恢复回放阶段是否应该被跳过。
     *
     * @param nodeId 当前节点 id
     * @return true 表示当前节点已经在中断前执行过，恢复时只需要跳过
     */
    public synchronized boolean shouldSkipNodeDuringResume(String nodeId) {
        if (!this.resuming || nodeId == null || nodeId.isBlank()) {
            return false;
        }
        return this.completedNodeIds.contains(nodeId);
    }

    /**
     * 记录一个已经成功执行过的节点。
     *
     * @param nodeId 节点 id
     */
    public synchronized void markNodeCompleted(String nodeId) {
        if (nodeId == null || nodeId.isBlank() || this.completedNodeIds.contains(nodeId)) {
            return;
        }
        this.completedNodeIds.add(nodeId);
    }

}
