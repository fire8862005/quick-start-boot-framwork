package org.dw.ai.orchestration.liteflow.gateway;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

/**
 * 基于 LiteFlow 的 Agent 网关。
 */
public class LiteflowAgentGateway implements AgentGateway {

    private final FlowExecutor flowExecutor;

    private final AgentRuntimeService agentRuntimeService;

    public LiteflowAgentGateway(FlowExecutor flowExecutor, AgentRuntimeService agentRuntimeService) {
        this.flowExecutor = flowExecutor;
        this.agentRuntimeService = agentRuntimeService;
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
            return this.agentRuntimeService.toResponse(latestState.getRunId());
        }
        Exception cause = response.getCause();
        if (cause instanceof AgentInterruptException interruptException) {
            latestState.setPendingApproval(interruptException.getApprovalRequest());
            this.agentRuntimeService.interrupt(latestState, interruptException.getInterruptType(), interruptException.getMessage());
            this.agentRuntimeService.saveCheckpoint(latestState);
            return this.agentRuntimeService.toResponse(latestState.getRunId());
        }
        String errorMessage = cause == null ? response.getMessage() : cause.getMessage();
        this.agentRuntimeService.fail(latestState, errorMessage);
        this.agentRuntimeService.saveCheckpoint(latestState);
        return this.agentRuntimeService.toResponse(latestState.getRunId());
    }

}
