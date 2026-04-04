package org.dw.ai.orchestration.liteflow;

import org.dw.ai.api.model.AgentState;

import com.yomahub.liteflow.slot.DefaultContext;

/**
 * LiteFlow 执行上下文，统一承载 AgentState。
 */
public class AgentFlowContext extends DefaultContext {

    private AgentState state;

    public AgentState getState() {
        return state;
    }

    public void setState(AgentState state) {
        this.state = state;
    }

}
