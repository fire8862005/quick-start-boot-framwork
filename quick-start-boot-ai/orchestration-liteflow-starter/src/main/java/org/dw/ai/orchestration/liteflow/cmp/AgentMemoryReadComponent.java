package org.dw.ai.orchestration.liteflow.cmp;

import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置长期记忆读取组件。
 */
@LiteflowComponent("agentMemoryReadCmp")
public class AgentMemoryReadComponent extends AbstractAgentNodeComponent {

    @Autowired
    private AgentMemoryStore agentMemoryStore;

    @Autowired
    private AgentExecutionOptions agentExecutionOptions;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState state = flowContext.getState();
        if (state.getInputText() == null || state.getInputText().isBlank()) {
            return;
        }
        state.getRetrievedMemories().clear();
        state.getRetrievedMemories().addAll(this.agentMemoryStore.search(new AgentMemoryQuery(
                state.getOwnerId(),
                state.getSessionId(),
                state.getInputText(),
                this.agentExecutionOptions.memoryTopK())));
    }

}
