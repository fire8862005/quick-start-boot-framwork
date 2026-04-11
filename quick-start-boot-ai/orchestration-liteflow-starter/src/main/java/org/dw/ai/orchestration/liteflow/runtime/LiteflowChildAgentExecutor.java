package org.dw.ai.orchestration.liteflow.runtime;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.constant.AgentChildExecutionMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.core.runtime.AgentStreamEventPublisherSupport;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.runtime.AgentStreamIdentityResolver;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

/**
 * LiteFlow 子 agent 执行器。
 *
 * <p>
 * Phase3 child-run 版语义：
 * 子 agent 拥有独立 runId，并通过 relation + 生命周期事件与 parent run 关联。
 */
public class LiteflowChildAgentExecutor implements ChildAgentExecutor {

    private final FlowExecutor flowExecutor;

    private final AgentRuntimeService agentRuntimeService;

    private final AgentStreamPublisher agentStreamPublisher;

    public LiteflowChildAgentExecutor(FlowExecutor flowExecutor,
                                      AgentRuntimeService agentRuntimeService,
                                      AgentStreamPublisher agentStreamPublisher) {
        this.flowExecutor = flowExecutor;
        this.agentRuntimeService = agentRuntimeService;
        this.agentStreamPublisher = agentStreamPublisher;
    }

    @Override
    public AgentChildDispatchResult execute(AgentState parentState, AgentChildExecutionRequest request) {
        AgentChildDispatchResult replayedCompletedChild = tryReuseCompletedWaitingChild(parentState);
        if (replayedCompletedChild != null) {
            return replayedCompletedChild;
        }
        AgentState childState = this.agentRuntimeService.initializeChildRunState(parentState, request);
        AgentStreamIdentityResolver.AgentIdentity parentIdentity = AgentStreamIdentityResolver.resolve(parentState);
        clearParentWaitingChild(parentState);
        String dispatchNodeId = resolveDispatchNodeId(parentState, request);
        this.agentRuntimeService.createRun(childState);
        String rootRunId = resolveRootRunId(parentState);
        this.agentRuntimeService.saveRunRelation(new AgentRunRelationRecord(
                childState.getRunId(),
                parentState.getRunId(),
                rootRunId,
                parentIdentity.agentId(),
                childState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
                dispatchNodeId,
                "child-run",
                normalizeTextAttribute(request == null ? null : request.attributes(), AgentChildExecutionMetadataKeys.ROUTE_KEY),
                normalizeTextAttribute(request == null ? null : request.attributes(), AgentChildExecutionMetadataKeys.SPECIALIST_KIND),
                java.time.LocalDateTime.now()));
        long[] sequence = new long[]{1L};
        publishLifecycle(childState, sequence, AgentStreamEventType.AGENT_SPAWNED, buildSpawnedPayload(childState, request));
        publishLifecycle(childState, sequence, AgentStreamEventType.AGENT_HANDOFF,
                buildHandoffPayload(parentState, childState, request));
        publishLifecycle(childState, sequence, AgentStreamEventType.AGENT_STARTED, payloadOf(
                "workflowId", childState.getWorkflowId(),
                null, null));

        LiteflowResponse response;
        try {
            response = this.flowExecutor.execute2Resp(childState.getWorkflowId(), childState, AgentFlowContext.class);
        }
        catch (Throwable throwable) {
            String errorMessage = resolveErrorMessage(null, throwable);
            publishAgentFailed(childState, sequence, errorMessage);
            throw throwable instanceof IllegalStateException illegalStateException
                    ? illegalStateException
                    : new IllegalStateException("子 agent 执行失败: " + errorMessage, throwable);
        }
        AgentState latestState = extractState(response, childState);
        if (response != null && response.isSuccess()) {
            AgentResponse childResponse = new AgentResponse(
                    latestState.getRunId(),
                    latestState.getWorkflowId(),
                    AgentRunStatus.COMPLETED,
                    latestState.getCurrentNodeId(),
                    latestState.getOutputText(),
                    null,
                    null,
                    List.of());
            publishLifecycle(latestState, sequence, AgentStreamEventType.AGENT_COMPLETED, payloadOf(
                    "workflowId", latestState.getWorkflowId(),
                    "outputText", latestState.getOutputText()));
            clearParentWaitingChild(parentState);
            return buildDispatchResult(parentState, childState, childResponse);
        }
        if (response != null && response.getCause() instanceof AgentInterruptException interruptException) {
            ApprovalRequest approvalRequest = interruptException.getApprovalRequest();
            if (approvalRequest != null) {
                // child approval interrupt 只让 child 自己持有 pendingApproval，parent 继续保持 WAITING_CHILD 只绑定 waitingChild* 元数据
                latestState.awaitApproval(approvalRequest);
            }
            this.agentRuntimeService.interrupt(latestState, interruptException.getInterruptType(), interruptException.getMessage());
            this.agentRuntimeService.saveCheckpoint(latestState);
            bindParentWaitingChild(parentState, latestState, dispatchNodeId);
            throw new AgentInterruptException(InterruptType.MANUAL,
                    "child run waiting: " + latestState.getRunId(), null);
        }
        clearParentWaitingChild(parentState);
        String errorMessage = resolveErrorMessage(response, null);
        publishAgentFailed(latestState, sequence, errorMessage);
        throw new IllegalStateException("子 agent 执行失败: " + errorMessage);
    }

    /**
     * parent 在 WAITING_CHILD -> replay continuation 场景下会重新进入派发节点。
     *
     * <p>
     * 这里优先检查等待中的 child run 是否已经完成；如果已完成，就直接回放 child 响应，
     * 避免 parent 继续执行时再次派生一条重复 child run。
     */
    private AgentChildDispatchResult tryReuseCompletedWaitingChild(AgentState parentState) {
        if (parentState == null) {
            return null;
        }
        String waitingChildRunId = parentState.getAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
        if (waitingChildRunId == null || waitingChildRunId.isBlank()) {
            return null;
        }
        AgentRunRelationRecord relationRecord = this.agentRuntimeService.findRunRelation(waitingChildRunId)
                .orElse(null);
        if (relationRecord == null) {
            throw new IllegalStateException("WAITING_CHILD 状态缺少 child run relation: " + waitingChildRunId);
        }
        if (!parentState.getRunId().equals(relationRecord.parentRunId())) {
            throw new IllegalStateException("WAITING_CHILD 关系与当前 parent run 不匹配: expected="
                    + parentState.getRunId() + ", actual=" + relationRecord.parentRunId());
        }
        AgentResponse childResponse = this.agentRuntimeService.toResponse(waitingChildRunId);
        if (childResponse.status() != AgentRunStatus.COMPLETED) {
            throw new IllegalStateException("child run 尚未完成，无法继续 parent run: " + waitingChildRunId);
        }
        clearParentWaitingChild(parentState);
        return new AgentChildDispatchResult(
                relationRecord.childAgentId(),
                relationRecord.parentRunId(),
                relationRecord.parentAgentId(),
                relationRecord.rootRunId(),
                parentState.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID),
                childResponse);
    }

    private static AgentChildDispatchResult buildDispatchResult(AgentState parentState,
                                                                AgentState childState,
                                                                AgentResponse childResponse) {
        AgentStreamIdentityResolver.AgentIdentity parentIdentity = AgentStreamIdentityResolver.resolve(parentState);
        return new AgentChildDispatchResult(
                childState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
                parentState.getRunId(),
                parentIdentity.agentId(),
                resolveRootRunId(parentState),
                parentIdentity.rootAgentId(),
                childResponse);
    }

    private static String resolveDispatchNodeId(AgentState parentState, AgentChildExecutionRequest request) {
        String routedNodeId = normalizeTextAttribute(request == null ? null : request.attributes(),
                AgentChildExecutionMetadataKeys.ROUTE_NODE_ID);
        if (routedNodeId != null) {
            return routedNodeId;
        }
        return parentState == null ? null : parentState.getCurrentNodeId();
    }

    private static String resolveRootRunId(AgentState state) {
        if (state == null) {
            return null;
        }
        String rootRunId = state.getAttribute(AgentStateAttributeKeys.ROOT_RUN_ID);
        if (rootRunId == null || rootRunId.isBlank()) {
            return state.getRunId();
        }
        return rootRunId;
    }

    private static void bindParentWaitingChild(AgentState parentState, AgentState childState, String dispatchNodeId) {
        if (parentState == null || childState == null) {
            return;
        }
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID, childState.getRunId());
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID,
                childState.getAttribute(AgentStateAttributeKeys.AGENT_ID));
        parentState.putAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID, dispatchNodeId);
    }

    private static void clearParentWaitingChild(AgentState parentState) {
        if (parentState == null) {
            return;
        }
        parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_RUN_ID);
        parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_AGENT_ID);
        parentState.removeAttribute(AgentStateAttributeKeys.WAITING_CHILD_DISPATCH_NODE_ID);
    }

    private AgentState extractState(LiteflowResponse response, AgentState fallback) {
        if (response == null) {
            return fallback;
        }
        AgentFlowContext flowContext = response.getContextBean(AgentFlowContext.class);
        if (flowContext == null || flowContext.getState() == null) {
            return fallback;
        }
        return flowContext.getState();
    }

    private void publishLifecycle(AgentState state,
                                  long[] sequence,
                                  AgentStreamEventType eventType,
                                  Object payload) {
        AgentStreamEventPublisherSupport.publish(this.agentStreamPublisher, state, null, null, sequence[0]++,
                eventType, AgentStreamPayloadType.STATUS, payload);
    }

    private void publishAgentFailed(AgentState state, long[] sequence, String errorMessage) {
        publishLifecycle(state, sequence, AgentStreamEventType.AGENT_FAILED, payloadOf(
                "workflowId", state == null ? null : state.getWorkflowId(),
                "error", errorMessage));
    }

    /**
     * AGENT_SPAWNED 事件统一在这里组装 payload，避免调用点分散后出现字段漂移。
     */
    private static Map<String, Object> buildSpawnedPayload(AgentState childState, AgentChildExecutionRequest request) {
        Map<String, Object> basePayload = payloadOf(
                "childWorkflowId", childState.getWorkflowId(),
                "agentRole", normalizeAgentRole(request.agentRole()));
        return mergeRouterMetadata(basePayload, request == null ? null : request.attributes());
    }

    /**
     * AGENT_HANDOFF 事件统一在这里组装 payload，确保与 AGENT_SPAWNED 的路由元数据口径一致。
     */
    private static Map<String, Object> buildHandoffPayload(AgentState parentState,
                                                           AgentState childState,
                                                           AgentChildExecutionRequest request) {
        Map<String, Object> basePayload = payloadOf(
                "fromAgentId", parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
                "toAgentId", childState.getAttribute(AgentStateAttributeKeys.AGENT_ID));
        return mergeRouterMetadata(basePayload, request == null ? null : request.attributes());
    }

    /**
     * 把路由元数据映射为生命周期事件稳定字段，缺省值统一忽略，避免覆盖已有 payload 语义。
     */
    private static Map<String, Object> mergeRouterMetadata(Map<String, Object> payload, Map<String, Object> attributes) {
        Map<String, Object> mergedPayload = new LinkedHashMap<>();
        if (payload != null && !payload.isEmpty()) {
            mergedPayload.putAll(payload);
        }
        putIfPresent(mergedPayload, "routeNodeId",
                normalizeTextAttribute(attributes, AgentChildExecutionMetadataKeys.ROUTE_NODE_ID));
        putIfPresent(mergedPayload, "routeKey",
                normalizeTextAttribute(attributes, AgentChildExecutionMetadataKeys.ROUTE_KEY));
        putIfPresent(mergedPayload, "specialistKind",
                normalizeTextAttribute(attributes, AgentChildExecutionMetadataKeys.SPECIALIST_KIND));
        return Map.copyOf(mergedPayload);
    }

    /**
     * 生命周期事件当前只需要轻量结构，但 `Map.of(...)` 不接受 null，这里统一做一次去空封装，
     * 避免 child workflow / role / outputText 缺省时把执行链路打断。
     */
    private static Map<String, Object> payloadOf(String key1, Object value1, String key2, Object value2) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putIfPresent(payload, key1, value1);
        putIfPresent(payload, key2, value2);
        return Map.copyOf(payload);
    }

    private static void putIfPresent(Map<String, Object> payload, String key, Object value) {
        if (key == null || key.isBlank() || value == null) {
            return;
        }
        payload.put(key, value);
    }

    private static String normalizeAgentRole(String agentRole) {
        if (agentRole == null) {
            return "child";
        }
        String normalized = agentRole.trim();
        if (normalized.isBlank() || "null".equalsIgnoreCase(normalized)) {
            return "child";
        }
        return normalized;
    }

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

    private static String resolveErrorMessage(LiteflowResponse response, Throwable throwable) {
        if (throwable != null && throwable.getMessage() != null && !throwable.getMessage().isBlank()) {
            return throwable.getMessage();
        }
        if (response == null) {
            return "unknown";
        }
        if (response.getCause() != null && response.getCause().getMessage() != null
                && !response.getCause().getMessage().isBlank()) {
            return response.getCause().getMessage();
        }
        if (response.getMessage() != null && !response.getMessage().isBlank()) {
            return response.getMessage();
        }
        return "unknown";
    }
}
