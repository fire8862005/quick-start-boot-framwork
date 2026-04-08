package org.dw.ai.core.runtime;

import java.util.List;
import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.ApprovalRequest;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * checkpoint 持久化专用快照。
 *
 * <p>
 * 这里只保留“可稳定持久化”的运行状态：
 * 基础上下文、消息、工具待执行列表、长期记忆命中、工具结果、审批挂起信息、
 * 以及恢复所需的历史成功节点与路由记录。
 *
 * <p>
 * 像 resumeCommand、resuming、恢复回放中的临时消费计数这类“单次内存运行态”
 * 不进入快照，恢复时重新计算，避免持久化结构和内存控制语义耦合得过紧。
 */
public record AgentStateSnapshot(
        String runId,
        String workflowId,
        String ownerId,
        String sessionId,
        String inputText,
        String outputText,
        String errorMessage,
        String currentNodeId,
        String agentId,
        String parentAgentId,
        String rootAgentId,
        String systemPrompt,
        long checkpointSequence,
        int toolLoopIteration,
        List<AgentToolCallRequest> pendingToolCalls,
        ApprovalRequest pendingApproval,
        List<AgentMessage> messages,
        List<AgentMemoryRecord> retrievedMemories,
        List<AgentToolCallResult> toolResults,
        Map<String, Integer> completedNodeVisitCounts,
        Map<String, List<Boolean>> ifRouteHistory,
        Map<String, List<String>> switchRouteHistory,
        Map<String, Object> attributes) {

    private static final AttributeKey<String> PARENT_AGENT_ID =
            AttributeKey.valueOf("parentAgentId", String.class);

    private static final AttributeKey<String> ROOT_AGENT_ID =
            AttributeKey.valueOf("rootAgentId", String.class);

    /**
     * 从运行态构建可持久化快照。
     *
     * @param state 运行态
     * @return 快照对象
     */
    public static AgentStateSnapshot fromState(AgentState state) {
        String agentId = state.getAttribute(AgentStateAttributeKeys.AGENT_ID);
        String parentAgentId = state.getAttribute(PARENT_AGENT_ID);
        String rootAgentId = state.getAttribute(ROOT_AGENT_ID);
        if (rootAgentId == null || rootAgentId.isBlank()) {
            // 运行态若未显式写入 root，则默认回退到 agentId，保证身份链路最少可用。
            rootAgentId = agentId;
        }
        return new AgentStateSnapshot(
                state.getRunId(),
                state.getWorkflowId(),
                state.getOwnerId(),
                state.getSessionId(),
                state.getInputText(),
                state.getOutputText(),
                state.getErrorMessage(),
                state.getCurrentNodeId(),
                agentId,
                parentAgentId,
                rootAgentId,
                state.getSystemPrompt(),
                state.getCheckpointSequence(),
                state.getToolLoopIteration(),
                state.snapshotPendingToolCalls(),
                copyApprovalRequest(state.getPendingApproval()),
                copyMessages(state.snapshotMessages()),
                copyMemories(state.snapshotRetrievedMemories()),
                state.snapshotToolResults(),
                state.snapshotCompletedNodeVisitCounts(),
                state.snapshotIfRouteHistory(),
                state.snapshotSwitchRouteHistory(),
                state.snapshotAttributes());
    }

    /**
     * 把快照恢复成运行态对象。
     *
     * @return 新的运行态
     */
    public AgentState toState() {
        AgentState state = new AgentState();
        state.bindRunContext(this.runId, this.workflowId, this.ownerId, this.sessionId, this.inputText);
        state.updateOutputText(this.outputText);
        state.updateErrorMessage(this.errorMessage);
        state.moveToNode(this.currentNodeId);
        state.cacheSystemPrompt(this.systemPrompt);
        state.restoreCheckpointSequence(this.checkpointSequence);
        state.updateToolLoopIteration(this.toolLoopIteration);
        state.replacePendingToolCalls(this.pendingToolCalls);
        state.awaitApproval(this.pendingApproval);
        state.replaceMessages(this.messages);
        state.replaceRetrievedMemories(this.retrievedMemories);
        state.replaceToolResults(this.toolResults);
        state.replaceCompletedNodeVisitCounts(this.completedNodeVisitCounts);
        state.replaceIfRouteHistory(this.ifRouteHistory);
        state.replaceSwitchRouteHistory(this.switchRouteHistory);
        state.replaceAttributes(this.attributes);

        // attributes 恢复后再补一遍身份字段，保证“显式字段”覆盖历史 attributes 的脏数据或缺失。
        String effectiveAgentId = normalizeBlank(this.agentId);
        if (effectiveAgentId == null) {
            effectiveAgentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.AGENT_ID));
        }
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, effectiveAgentId);

        String effectiveParentAgentId = normalizeBlank(this.parentAgentId);
        if (effectiveParentAgentId == null) {
            effectiveParentAgentId = normalizeBlank(state.getAttribute(PARENT_AGENT_ID));
        }
        state.putAttribute(PARENT_AGENT_ID, effectiveParentAgentId);

        String effectiveRootAgentId = normalizeBlank(this.rootAgentId);
        if (effectiveRootAgentId == null) {
            effectiveRootAgentId = normalizeBlank(state.getAttribute(ROOT_AGENT_ID));
        }
        if (effectiveRootAgentId == null) {
            effectiveRootAgentId = effectiveAgentId;
        }
        state.putAttribute(ROOT_AGENT_ID, effectiveRootAgentId);
        return state;
    }

    private static String normalizeBlank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isBlank() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private static ApprovalRequest copyApprovalRequest(ApprovalRequest approvalRequest) {
        if (approvalRequest == null) {
            return null;
        }
        return new ApprovalRequest(
                approvalRequest.approvalId(),
                approvalRequest.runId(),
                approvalRequest.workflowId(),
                approvalRequest.title(),
                approvalRequest.message(),
                approvalRequest.createdAt(),
                approvalRequest.metadata() == null ? Map.of() : Map.copyOf(approvalRequest.metadata()));
    }

    private static List<AgentMessage> copyMessages(List<AgentMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        return messages.stream()
                .map(AgentStateSnapshot::copyMessage)
                .toList();
    }

    private static AgentMessage copyMessage(AgentMessage message) {
        if (message == null) {
            return new AgentMessage(AgentMessageRole.SYSTEM, "", Map.of());
        }
        return new AgentMessage(
                message.role(),
                message.content(),
                message.metadata() == null ? Map.of() : Map.copyOf(message.metadata()));
    }

    private static List<AgentMemoryRecord> copyMemories(List<AgentMemoryRecord> memories) {
        if (memories == null || memories.isEmpty()) {
            return List.of();
        }
        return memories.stream()
                .map(AgentStateSnapshot::copyMemory)
                .toList();
    }

    private static AgentMemoryRecord copyMemory(AgentMemoryRecord memory) {
        if (memory == null) {
            return null;
        }
        return new AgentMemoryRecord(
                memory.id(),
                memory.ownerId(),
                memory.sessionId(),
                memory.content(),
                memory.memoryType(),
                memory.importance(),
                memory.createdAt(),
                memory.metadata() == null ? Map.of() : Map.copyOf(memory.metadata()));
    }

}
