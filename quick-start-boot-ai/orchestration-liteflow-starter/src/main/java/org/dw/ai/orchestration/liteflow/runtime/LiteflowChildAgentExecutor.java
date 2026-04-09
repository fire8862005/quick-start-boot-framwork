package org.dw.ai.orchestration.liteflow.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.core.runtime.AgentStreamEventPublisherSupport;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

/**
 * LiteFlow 子 agent 执行器。
 *
 * <p>
 * Phase3 第一版保持“单 runId、多 agent scope”的运行时语义：
 * 子 agent 在同一条 run 内执行独立 workflow，并通过 `AGENT_*` 事件暴露生命周期。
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
    public AgentResponse execute(AgentState parentState, AgentChildExecutionRequest request) {
        AgentState childState = this.agentRuntimeService.initializeChildState(parentState, request);
        long[] sequence = new long[]{1L};
        publishLifecycle(childState, sequence, AgentStreamEventType.AGENT_SPAWNED, payloadOf(
                "childWorkflowId", childState.getWorkflowId(),
                "agentRole", normalizeAgentRole(request.agentRole())));
        publishLifecycle(childState, sequence, AgentStreamEventType.AGENT_HANDOFF, payloadOf(
                "fromAgentId", parentState.getAttribute(AgentStateAttributeKeys.AGENT_ID),
                "toAgentId", childState.getAttribute(AgentStateAttributeKeys.AGENT_ID)));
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
                    null);
            publishLifecycle(latestState, sequence, AgentStreamEventType.AGENT_COMPLETED, payloadOf(
                    "workflowId", latestState.getWorkflowId(),
                    "outputText", latestState.getOutputText()));
            return childResponse;
        }
        String errorMessage = resolveErrorMessage(response, null);
        publishAgentFailed(latestState, sequence, errorMessage);
        throw new IllegalStateException("子 agent 执行失败: " + errorMessage);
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
