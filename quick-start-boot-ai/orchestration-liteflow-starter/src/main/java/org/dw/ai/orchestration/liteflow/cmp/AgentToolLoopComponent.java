package org.dw.ai.orchestration.liteflow.cmp;

import org.dw.ai.core.runtime.AgentToolLoopService;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置模型 + 工具循环组件。
 */
@LiteflowComponent("agentToolLoopCmp")
public class AgentToolLoopComponent extends AbstractAgentNodeComponent {

    @Autowired
    private AgentToolLoopService agentToolLoopService;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        this.agentToolLoopService.execute(flowContext.getState());
    }

}
