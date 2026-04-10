package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import org.dw.ai.api.constant.ApprovalMetadataKeys;
import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentCheckpoint;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentNodeStatus;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.core.support.AgentIds;
import quick.start.boot.json.api.JsonOperations;

/**
 * Agent 运行时服务，统一负责 run、checkpoint、节点执行与中断持久化。
 */
public class AgentRuntimeService {

    private final RunStore runStore;

    private final CheckpointStore checkpointStore;

    private final AgentObserver observer;

    private final JsonOperations jsonOperations;

    private final AgentIdentityAllocator agentIdentityAllocator;

    public AgentRuntimeService(RunStore runStore,
                               CheckpointStore checkpointStore,
                               AgentObserver observer,
                               JsonOperations jsonOperations) {
        this(runStore, checkpointStore, observer, jsonOperations, new AgentIdentityAllocator());
    }

    public AgentRuntimeService(RunStore runStore,
                               CheckpointStore checkpointStore,
                               AgentObserver observer,
                               JsonOperations jsonOperations,
                               AgentIdentityAllocator agentIdentityAllocator) {
        this.runStore = runStore;
        this.checkpointStore = checkpointStore;
        this.observer = observer;
        this.jsonOperations = jsonOperations;
        this.agentIdentityAllocator = agentIdentityAllocator;
    }

    public AgentState initializeState(AgentRequest request) {
        AgentState state = new AgentState();
        Map<String, Object> requestAttributes = request.attributes();
        String requestedRunId = requestAttributes == null
                ? null
                : String.valueOf(requestAttributes.get(AgentRequestMetadataKeys.INTERNAL_RUN_ID));
        if (requestedRunId == null || requestedRunId.isBlank() || "null".equalsIgnoreCase(requestedRunId)) {
            requestedRunId = AgentIds.newId();
        }
        state.bindRunContext(requestedRunId, request.workflowId(), request.ownerId(), request.sessionId(), request.input());
        state.putAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES, requestAttributes);

        String agentId = normalizeTextAttribute(requestAttributes, AgentRequestMetadataKeys.AGENT_ID);
        if (agentId == null) {
            // 当外部没有指定 agentId 时，默认把本次 run 当作一条“根 agent 链路”。
            agentId = "agent:" + requestedRunId + ":root";
        }
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, agentId);

        String parentAgentId = normalizeTextAttribute(requestAttributes, AgentRequestMetadataKeys.PARENT_AGENT_ID);
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, parentAgentId);

        String rootAgentId = normalizeTextAttribute(requestAttributes, AgentRequestMetadataKeys.ROOT_AGENT_ID);
        if (rootAgentId == null) {
            rootAgentId = agentId;
        }
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, rootAgentId);

        state.appendMessage(new org.dw.ai.api.model.AgentMessage(
                org.dw.ai.api.model.AgentMessageRole.USER, request.input()));
        return state;
    }

    public AgentState restoreState(String runId, ResumeCommand resumeCommand) {
        AgentRunRecord runRecord = this.runStore.findRun(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到运行记录: " + runId));
        AgentState state = loadLatestState(runId);
        if (runRecord.status() == AgentRunStatus.WAITING_CHILD) {
            String waitingChildRunId = state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
            if (waitingChildRunId != null && !waitingChildRunId.isBlank()) {
                throw new IllegalStateException("当前运行正在等待 child run 完成，请恢复子运行: " + waitingChildRunId);
            }
            throw new IllegalStateException("当前运行状态不允许恢复: " + runRecord.status().getCode());
        }
        if (runRecord.status() != AgentRunStatus.WAITING_APPROVAL && runRecord.status() != AgentRunStatus.INTERRUPTED) {
            throw new IllegalStateException("当前运行状态不允许恢复: " + runRecord.status().getCode());
        }
        state.attachResumeCommand(resumeCommand);
        state.beginResumeReplay();
        applyResumeCommand(state, resumeCommand);
        return state;
    }

    /**
     * 为“child 已完成，parent 需要继续执行”场景恢复等待中的 parent state。
     *
     * <p>
     * 这是运行时内部 continuation 入口，不暴露给外部 resume API，
     * 这样可以保持“外部 resume 只恢复目标 run”与“内部 parent continuation”两套语义边界清晰。
     *
     * @param runId parent run id
     * @param expectedChildRunId 当前已完成的 child run id
     * @return 可继续执行的 parent state
     */
    public AgentState restoreWaitingChildParentState(String runId, String expectedChildRunId) {
        AgentRunRecord runRecord = this.runStore.findRun(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到运行记录: " + runId));
        if (runRecord.status() != AgentRunStatus.WAITING_CHILD) {
            throw new IllegalStateException("当前运行并未等待 child: " + runRecord.status().getCode());
        }
        AgentState state = loadLatestState(runId);
        String waitingChildRunId = state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
        if (expectedChildRunId != null && !expectedChildRunId.isBlank() && !expectedChildRunId.equals(waitingChildRunId)) {
            throw new IllegalStateException("等待中的 child run 不匹配，期望: " + expectedChildRunId + "，实际: " + waitingChildRunId);
        }
        state.clearResumeCommand();
        state.beginResumeReplay();
        return state;
    }

    /**
     * 基于父级运行态初始化子 agent state。
     *
     * <p>
     * Phase3 第一版保持单 runId 语义：子 agent 与父级共享同一个 runId、ownerId、sessionId，
     * 只切换 workflowId / input / agent 身份三元组。
     *
     * @param parentState 父级 state
     * @param request 子 agent 请求
     * @return 初始化后的子 agent state
     */
    public AgentState initializeChildState(AgentState parentState, AgentChildExecutionRequest request) {
        AgentState child = new AgentState();
        child.bindRunContext(parentState.getRunId(), request.workflowId(), parentState.getOwnerId(),
                parentState.getSessionId(), request.input());
        child.putAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES, request.attributes());

        // 子 agent 身份传播复用统一解析口径，避免父级缺少 ROOT_AGENT_ID 时把子级错误降级为新的 root。
        AgentStreamIdentityResolver.AgentIdentity parentIdentity = AgentStreamIdentityResolver.resolve(parentState);
        AgentIdentityAllocator.AllocatedIdentity identity = this.agentIdentityAllocator.allocateChild(
                parentState.getRunId(),
                parentIdentity.agentId(),
                parentIdentity.rootAgentId(),
                request.agentRole());
        child.putAttribute(AgentStateAttributeKeys.AGENT_ID, identity.agentId());
        child.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, identity.parentAgentId());
        child.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, identity.rootAgentId());
        child.appendMessage(new AgentMessage(AgentMessageRole.USER, request.input()));
        return child;
    }

    /**
     * 基于父级运行态初始化独立 child run。
     *
     * <p>
     * 这里不再复用 parent runId，而是为 child 分配新的 runId，
     * 让 child interrupt / resume 可以独立挂在自己的 run 上。
     *
     * @param parentState 父级 state
     * @param request child 请求
     * @return child run state
     */
    public AgentState initializeChildRunState(AgentState parentState, AgentChildExecutionRequest request) {
        AgentState child = new AgentState();
        String childRunId = AgentIds.newId();
        child.bindRunContext(childRunId, request.workflowId(), parentState.getOwnerId(),
                parentState.getSessionId(), request.input());
        child.putAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES, request.attributes());

        AgentStreamIdentityResolver.AgentIdentity parentIdentity = AgentStreamIdentityResolver.resolve(parentState);
        AgentIdentityAllocator.AllocatedIdentity identity = this.agentIdentityAllocator.allocateChild(
                childRunId,
                parentIdentity.agentId(),
                parentIdentity.rootAgentId(),
                request.agentRole());
        child.putAttribute(AgentStateAttributeKeys.AGENT_ID, identity.agentId());
        child.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, identity.parentAgentId());
        child.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, identity.rootAgentId());
        child.appendMessage(new AgentMessage(AgentMessageRole.USER, request.input()));
        return child;
    }

    public void saveRunRelation(AgentRunRelationRecord relationRecord) {
        this.runStore.saveRunRelation(relationRecord);
    }

    public Optional<AgentRunRelationRecord> findRunRelation(String runId) {
        return this.runStore.findRunRelation(runId);
    }

    public void markWaitingChild(AgentState parentState, AgentChildDispatchResult dispatchResult) {
        if (parentState == null || dispatchResult == null || dispatchResult.childResponse() == null) {
            return;
        }
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, dispatchResult.childResponse().runId());
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID, dispatchResult.childAgentId());
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID, parentState.getCurrentNodeId());
        updateRun(parentState, AgentRunStatus.WAITING_CHILD, null);
        saveCheckpoint(parentState);
    }

    public void createRun(AgentState state) {
        LocalDateTime now = LocalDateTime.now();
        AgentRunRecord runRecord = new AgentRunRecord(state.getRunId(), state.getWorkflowId(), state.getOwnerId(),
                state.getSessionId(), AgentRunStatus.CREATED, null, null, null, now, now);
        this.runStore.createRun(runRecord);
        saveCheckpoint(state);
        publish("agent.run.created", state, Map.of());
    }

    public void markRunning(AgentState state, String currentNodeId) {
        state.moveToNode(currentNodeId);
        updateRun(state, AgentRunStatus.RUNNING, null);
    }

    public void markWaitingTool(AgentState state) {
        updateRun(state, AgentRunStatus.WAITING_TOOL, null);
    }

    public void beforeNode(AgentState state, String nodeId) {
        state.moveToNode(nodeId);
        saveCheckpoint(state);
        publish("agent.node.start", state, Map.of("nodeId", nodeId));
    }

    public void afterNodeSuccess(AgentState state, String nodeId, LocalDateTime startedAt) {
        afterNodeSuccess(state, nodeId, startedAt, null);
    }

    public void afterNodeSuccess(AgentState state, String nodeId, LocalDateTime startedAt, String routeKey) {
        state.markNodeCompleted(nodeId);
        this.runStore.saveNodeExecution(new AgentNodeExecutionRecord(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                nodeId,
                AgentNodeStatus.SUCCEEDED,
                routeKey,
                null,
                startedAt,
                LocalDateTime.now()));
        saveCheckpoint(state);
        publish("agent.node.succeeded", state, Map.of("nodeId", nodeId));
    }

    public void afterNodeSkipped(AgentState state, String nodeId, LocalDateTime startedAt, String routeKey, String reason) {
        this.runStore.saveNodeExecution(new AgentNodeExecutionRecord(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                nodeId,
                AgentNodeStatus.SKIPPED,
                routeKey,
                reason,
                startedAt,
                LocalDateTime.now()));
        publish("agent.node.skipped", state, Map.of("nodeId", nodeId, "reason", reason));
    }

    public void afterNodeFailed(AgentState state, String nodeId, LocalDateTime startedAt, Exception exception) {
        this.runStore.saveNodeExecution(new AgentNodeExecutionRecord(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                nodeId,
                AgentNodeStatus.FAILED,
                null,
                exception.getMessage(),
                startedAt,
                LocalDateTime.now()));
        state.updateErrorMessage(exception.getMessage());
        saveCheckpoint(state);
        publish("agent.node.failed", state, Map.of("nodeId", nodeId, "error", exception.getMessage()));
    }

    public void afterNodeInterrupted(AgentState state, String nodeId, LocalDateTime startedAt, InterruptType type, String reason) {
        this.runStore.saveNodeExecution(new AgentNodeExecutionRecord(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                nodeId,
                AgentNodeStatus.INTERRUPTED,
                null,
                reason,
                startedAt,
                LocalDateTime.now()));
        this.runStore.saveInterrupt(new AgentInterrupt(AgentIds.newId(), state.getRunId(), nodeId, type, reason, LocalDateTime.now()));
        saveCheckpoint(state);
        publish("agent.node.interrupted", state, Map.of("nodeId", nodeId, "interruptType", type.getCode(), "reason", reason));
    }

    public void saveToolExecution(AgentToolExecutionRecord record) {
        this.runStore.saveToolExecution(record);
    }

    public void saveCheckpoint(AgentState state) {
        long nextSequence = state.advanceCheckpointSequence();
        this.checkpointStore.save(new AgentCheckpoint(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                state.getCurrentNodeId(),
                nextSequence,
                serializeState(state),
                LocalDateTime.now()));
    }

    public void complete(AgentState state) {
        updateRun(state, AgentRunStatus.COMPLETED, null);
    }

    public void interrupt(AgentState state, InterruptType type, String reason) {
        AgentRunStatus status;
        if (type == InterruptType.APPROVAL) {
            status = AgentRunStatus.WAITING_APPROVAL;
        }
        else if (state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID) != null) {
            status = AgentRunStatus.WAITING_CHILD;
        }
        else {
            status = AgentRunStatus.INTERRUPTED;
            // 只有 WAITING_CHILD 才保留 child 派发元数据，普通中断要及时清理，避免污染后续响应。
            state.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
            state.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID);
            state.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID);
        }
        updateRun(state, status, reason);
    }

    public void fail(AgentState state, String errorMessage) {
        state.updateErrorMessage(errorMessage);
        updateRun(state, AgentRunStatus.FAILED, errorMessage);
    }

    public AgentRunView getRunView(String runId) {
        AgentRunRecord runRecord = this.runStore.findRun(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到运行记录: " + runId));
        AgentState state = this.checkpointStore.findLatest(runId)
                .map(checkpoint -> deserializeState(checkpoint.stateJson()))
                .orElse(null);
        return new AgentRunView(runRecord.runId(), runRecord.workflowId(), runRecord.ownerId(), runRecord.sessionId(),
                runRecord.status(), runRecord.currentNodeId(), runRecord.outputText(), runRecord.errorMessage(),
                runRecord.createdAt(), runRecord.updatedAt(), state == null ? null : state.getPendingApproval(),
                state == null ? null : state.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID));
    }

    public AgentResponse toResponse(String runId) {
        AgentRunView runView = getRunView(runId);
        return new AgentResponse(runView.runId(), runView.workflowId(), runView.status(), runView.currentNodeId(),
                runView.outputText(), runView.errorMessage(), runView.pendingApproval(), runView.waitingChildRunId());
    }

    public AgentRunTreeView getRunTree(String runId) {
        AgentRunView root = getRunView(runId);
        var relations = this.runStore.findChildRunRelations(runId);
        var runs = relations.stream()
                .map(AgentRunRelationRecord::childRunId)
                .map(this::getRunView)
                .toList();
        return new AgentRunTreeView(root, runs, relations);
    }

    private void updateRun(AgentState state, AgentRunStatus status, String errorMessage) {
        AgentRunRecord existing = this.runStore.findRun(state.getRunId())
                .orElseThrow(() -> new IllegalArgumentException("未找到运行记录: " + state.getRunId()));
        AgentRunRecord updated = new AgentRunRecord(existing.runId(), existing.workflowId(), existing.ownerId(), existing.sessionId(),
                status, state.getCurrentNodeId(), state.getOutputText(), errorMessage, existing.createdAt(), LocalDateTime.now());
        this.runStore.updateRun(updated);
        publish("agent.run.status", state, Map.of("status", status.getCode(), "nodeId", state.getCurrentNodeId()));
    }

    private void publish(String eventName, AgentState state, Map<String, Object> attributes) {
        this.observer.observe(new AgentEvent(eventName, state.getRunId(), state.getWorkflowId(), state.getCurrentNodeId(),
                LocalDateTime.now(), attributes));
    }

    private String serializeState(AgentState state) {
        return this.jsonOperations.toJson(AgentStateSnapshot.fromState(state));
    }

    private AgentState loadLatestState(String runId) {
        AgentCheckpoint checkpoint = this.checkpointStore.findLatest(runId)
                .orElseThrow(() -> new IllegalArgumentException("未找到 checkpoint: " + runId));
        return deserializeState(checkpoint.stateJson());
    }

    private AgentState deserializeState(String stateJson) {
        AgentStateSnapshot snapshot = this.jsonOperations.fromJson(stateJson, AgentStateSnapshot.class);
        return snapshot.toState();
    }

    private void applyResumeCommand(AgentState state, ResumeCommand resumeCommand) {
        if (resumeCommand == null || resumeCommand.type() != org.dw.ai.api.model.ResumeCommandType.APPROVAL) {
            return;
        }
        if (state.getPendingApproval() == null || state.getPendingApproval().metadata() == null) {
            return;
        }
        Object approvalKind = state.getPendingApproval().metadata().get(ApprovalMetadataKeys.APPROVAL_KIND);
        if (!ApprovalMetadataKeys.APPROVAL_KIND_TOOL.equals(String.valueOf(approvalKind))) {
            return;
        }
        Object toolCallId = state.getPendingApproval().metadata().get(ApprovalMetadataKeys.TOOL_CALL_ID);
        if (toolCallId == null || String.valueOf(toolCallId).isBlank()) {
            return;
        }
        String toolCallIdText = String.valueOf(toolCallId);
        state.putAttribute(AgentStateAttributeKeys.toolApprovalDecision(toolCallIdText), resumeCommand.approvalDecision());
        if (resumeCommand.approvalDecision() == org.dw.ai.api.model.ApprovalDecision.APPROVED) {
            state.putAttribute(AgentStateAttributeKeys.toolApprovalGranted(toolCallIdText), Boolean.TRUE);
        }
        else {
            state.removeAttribute(AgentStateAttributeKeys.toolApprovalGranted(toolCallIdText));
        }
        // 工具审批恢复不再经过 agentApprovalCmp，因此在恢复前就要把挂起态清掉。
        state.clearPendingApproval();
        state.clearResumeCommand();
    }

    /**
     * 将 request.attributes 里的值归一化为字符串，并过滤空白内容。
     *
     * <p>
     * 这里特意把 "null" 文本也视为缺省，避免上游序列化/拼装时把 null 变成字符串后误入运行态。
     *
     * @param attributes 请求 attributes
     * @param key key
     * @return 去空白后的字符串，缺省时返回 null
     */
    private static String normalizeTextAttribute(Map<String, Object> attributes, String key) {
        if (attributes == null || attributes.isEmpty() || key == null || key.isBlank()) {
            return null;
        }
        Object value = attributes.get(key);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.isBlank() || "null".equalsIgnoreCase(text)) {
            return null;
        }
        return text;
    }

}
