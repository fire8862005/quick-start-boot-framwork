package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.core.NodeBooleanComponent;

/**
 * LiteFlow IF 节点基类，统一处理上下文和运行态记录。
 */
public abstract class AbstractAgentIfComponent extends NodeBooleanComponent {

    @Autowired
    protected AgentRuntimeService agentRuntimeService;

    @Override
    public final boolean processBoolean() throws Exception {
        AgentFlowContext flowContext = flowContext();
        AgentState state = flowContext.getState();
        LocalDateTime startedAt = LocalDateTime.now();
        if (state.shouldSkipNodeDuringResume(getNodeId())) {
            Boolean recordedRoute = state.getAttribute(AgentStateAttributeKeys.ifRoute(getNodeId()));
            if (recordedRoute == null) {
                throw new IllegalStateException("恢复链路缺少 IF 节点历史结果: " + getNodeId());
            }
            this.agentRuntimeService.afterNodeSkipped(state, getNodeId(), startedAt, String.valueOf(recordedRoute),
                    "恢复时沿用 IF 历史结果");
            return recordedRoute;
        }
        this.agentRuntimeService.beforeNode(state, getNodeId());
        try {
            boolean result = doProcessIf(flowContext);
            state.putAttribute(AgentStateAttributeKeys.ifRoute(getNodeId()), result);
            this.agentRuntimeService.afterNodeSuccess(state, getNodeId(), startedAt, String.valueOf(result));
            return result;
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

    protected abstract boolean doProcessIf(AgentFlowContext flowContext) throws Exception;

    protected AgentFlowContext flowContext() {
        AgentFlowContext flowContext = getContextBean(AgentFlowContext.class);
        if (flowContext.getState() == null) {
            flowContext.setState(getRequestData());
        }
        return flowContext;
    }

}
