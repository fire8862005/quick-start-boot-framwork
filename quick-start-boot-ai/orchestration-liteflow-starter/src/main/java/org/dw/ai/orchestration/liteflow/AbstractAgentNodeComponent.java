package org.dw.ai.orchestration.liteflow;

import java.time.LocalDateTime;

import org.dw.ai.api.model.AgentState;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.core.NodeComponent;

/**
 * LiteFlow 普通节点基类，统一处理上下文绑定、checkpoint 和节点执行记录。
 */
public abstract class AbstractAgentNodeComponent extends NodeComponent {

    @Autowired
    protected AgentRuntimeService agentRuntimeService;

    @Override
    public final void process() throws Exception {
        AgentFlowContext flowContext = flowContext();
        AgentState state = flowContext.getState();
        LocalDateTime startedAt = LocalDateTime.now();
        int historicalOccurrenceIndex = state.tryConsumeHistoricalNodeVisit(getNodeId());
        if (historicalOccurrenceIndex >= 0) {
            this.agentRuntimeService.afterNodeSkipped(state, getNodeId(), startedAt, null, "恢复时跳过已完成节点");
            return;
        }
        this.agentRuntimeService.beforeNode(state, getNodeId());
        try {
            doProcess(flowContext);
            this.agentRuntimeService.afterNodeSuccess(state, getNodeId(), startedAt);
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

    protected abstract void doProcess(AgentFlowContext flowContext) throws Exception;

    protected AgentFlowContext flowContext() {
        AgentFlowContext flowContext = getContextBean(AgentFlowContext.class);
        if (flowContext.getState() == null) {
            flowContext.setState(getRequestData());
        }
        return flowContext;
    }

}
