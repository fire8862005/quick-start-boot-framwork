package org.dw.ai.orchestration.liteflow.gateway;

import java.time.LocalDateTime;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 LiteFlow 的 Agent 网关。
 */
public class LiteflowAgentGateway implements AgentGateway {

    private static final Logger log = LoggerFactory.getLogger(LiteflowAgentGateway.class);

    private final FlowExecutor flowExecutor;

    private final AgentRuntimeService agentRuntimeService;

    private final AgentStreamPublisher agentStreamPublisher;

    public LiteflowAgentGateway(FlowExecutor flowExecutor,
                                AgentRuntimeService agentRuntimeService,
                                AgentStreamPublisher agentStreamPublisher) {
        this.flowExecutor = flowExecutor;
        this.agentRuntimeService = agentRuntimeService;
        this.agentStreamPublisher = agentStreamPublisher;
    }

    @Override
    public AgentResponse start(AgentRequest request) {
        AgentState state = this.agentRuntimeService.initializeState(request);
        this.agentRuntimeService.createRun(state);
        return execute(state);
    }

    @Override
    public AgentResponse resume(String runId, ResumeCommand command) {
        AgentState state = this.agentRuntimeService.restoreState(runId, command);
        return execute(state);
    }

    @Override
    public org.dw.ai.api.model.AgentRunView getRun(String runId) {
        return this.agentRuntimeService.getRunView(runId);
    }

    private AgentResponse execute(AgentState state) {
        LiteflowResponse response = this.flowExecutor.execute2Resp(state.getWorkflowId(), state, AgentFlowContext.class);
        AgentFlowContext flowContext = response.getContextBean(AgentFlowContext.class);
        AgentState latestState = flowContext != null && flowContext.getState() != null ? flowContext.getState() : state;
        if (response.isSuccess()) {
            this.agentRuntimeService.complete(latestState);
            AgentResponse finalResponse = this.agentRuntimeService.toResponse(latestState.getRunId());
            // SSE 的 final_message 只认 MESSAGE_COMPLETED，为避免“后续节点失败但 SSE 已发 final_message”，必须在全链路成功后再发布。
            publishMessageCompleted(latestState, finalResponse);
            return finalResponse;
        }
        Exception cause = response.getCause();
        if (cause instanceof AgentInterruptException interruptException) {
            latestState.awaitApproval(interruptException.getApprovalRequest());
            this.agentRuntimeService.interrupt(latestState, interruptException.getInterruptType(), interruptException.getMessage());
            this.agentRuntimeService.saveCheckpoint(latestState);
            return this.agentRuntimeService.toResponse(latestState.getRunId());
        }
        String errorMessage = cause == null ? response.getMessage() : cause.getMessage();
        this.agentRuntimeService.fail(latestState, errorMessage);
        this.agentRuntimeService.saveCheckpoint(latestState);
        return this.agentRuntimeService.toResponse(latestState.getRunId());
    }

    private void publishMessageCompleted(AgentState state, AgentResponse response) {
        if (state == null || response == null) {
            return;
        }
        AgentIdentity identity = resolveIdentity(state);
        safePublish(new AgentStreamEvent(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                identity.agentId(),
                identity.parentAgentId(),
                identity.rootAgentId(),
                state.getCurrentNodeId(),
                AgentIds.newId(),
                null,
                1L,
                AgentStreamEventType.MESSAGE_COMPLETED,
                AgentStreamPayloadType.MESSAGE,
                response,
                LocalDateTime.now()));
    }

    /**
     * 发布边界：事件发布失败不允许中断主流程，但需要可观测。
     */
    private void safePublish(AgentStreamEvent event) {
        if (this.agentStreamPublisher == null || event == null) {
            return;
        }
        try {
            this.agentStreamPublisher.publish(event);
        }
        catch (Throwable throwable) {
            log.warn("Agent 流事件发布失败，已忽略以保证主流程不中断: eventType={}, runId={}, workflowId={}, nodeId={}",
                    event.eventType(), event.runId(), event.workflowId(), event.nodeId(), throwable);
        }
    }

    private String resolveAgentId(AgentState state) {
        // 保留方法签名，避免误用；真实逻辑统一走 resolveIdentity
        return resolveIdentity(state).agentId();
    }

    /**
     * 统一从 AgentState 解析事件身份字段。
     * <p>
     * 优先使用显式身份字段；当显式字段缺失时，使用确定性的兜底规则避免“同一次运行不同发布点身份不一致”。
     */
    private AgentIdentity resolveIdentity(AgentState state) {
        if (state == null) {
            return new AgentIdentity(null, null, null);
        }
        String agentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.AGENT_ID));
        boolean isFallbackAgentId = false;
        if (agentId == null) {
            // 与运行时身份模型保持一致：显式 AGENT_ID 缺失时，稳定兜底为 agent:<runId>:root
            String runId = normalizeBlank(state.getRunId());
            if (runId != null) {
                agentId = "agent:" + runId + ":root";
                isFallbackAgentId = true;
            }
        }
        if (isFallbackAgentId) {
            // 发布侧兜底：agentId 使用兜底生成时，parent 必须归一为 null，root 必须归一为 agentId。
            return new AgentIdentity(agentId, null, agentId);
        }

        String parentAgentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID));
        String rootAgentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID));
        if (rootAgentId == null) {
            rootAgentId = agentId;
        }
        return new AgentIdentity(agentId, parentAgentId, rootAgentId);
    }

    private static String normalizeBlank(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isBlank() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private record AgentIdentity(String agentId, String parentAgentId, String rootAgentId) {
    }

}
