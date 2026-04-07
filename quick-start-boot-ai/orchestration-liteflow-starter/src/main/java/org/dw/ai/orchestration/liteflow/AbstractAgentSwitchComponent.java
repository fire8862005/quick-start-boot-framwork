package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;

import org.dw.ai.api.model.AgentState;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.core.NodeSwitchComponent;

/**
 * LiteFlow Switch 节点基类，统一处理上下文和运行态记录。
 */
public abstract class AbstractAgentSwitchComponent extends NodeSwitchComponent {

    @Autowired
    protected AgentRuntimeService agentRuntimeService;

    @Override
    public final String processSwitch() throws Exception {
        AgentFlowContext flowContext = flowContext();
        AgentState state = flowContext.getState();
        LocalDateTime startedAt = LocalDateTime.now();
        int historicalOccurrenceIndex = state.tryConsumeHistoricalNodeVisit(getNodeId());
        if (historicalOccurrenceIndex >= 0) {
            String recordedRoute = state.getRecordedSwitchRoute(getNodeId(), historicalOccurrenceIndex);
            if (recordedRoute == null || recordedRoute.isBlank()) {
                throw new IllegalStateException("恢复链路缺少 SWITCH 节点历史分支: " + getNodeId()
                        + "，occurrenceIndex=" + historicalOccurrenceIndex);
            }
            this.agentRuntimeService.afterNodeSkipped(state, getNodeId(), startedAt, recordedRoute,
                    "恢复时沿用 SWITCH 历史分支");
            return recordedRoute;
        }
        this.agentRuntimeService.beforeNode(state, getNodeId());
        try {
            String route = doProcessSwitch(flowContext);
            state.recordSwitchRoute(getNodeId(), route);
            this.agentRuntimeService.afterNodeSuccess(state, getNodeId(), startedAt, route);
            return route;
        }
        catch (AgentInterruptException ex) {
            this.agentRuntimeService.afterNodeInterrupted(state, getNodeId(), startedAt, ex.getInterruptType(), ex.getMessage());
            throw ex;
        }
        catch (Exception ex) {
            this.agentRuntimeService.afterNodeFailed(state, getNodeId(), startedAt, ex);
            throw ex;
        }
    }

    protected abstract String doProcessSwitch(AgentFlowContext flowContext) throws Exception;

    protected AgentFlowContext flowContext() {
        AgentFlowContext flowContext = getContextBean(AgentFlowContext.class);
        if (flowContext.getState() == null) {
            flowContext.setState(getRequestData());
        }
        return flowContext;
    }

}
