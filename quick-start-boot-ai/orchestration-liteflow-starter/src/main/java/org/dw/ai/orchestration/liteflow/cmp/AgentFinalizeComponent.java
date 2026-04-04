package org.dw.ai.orchestration.liteflow.cmp;

import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置结束组件。
 */
@LiteflowComponent("agentFinalizeCmp")
public class AgentFinalizeComponent extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        // 结束组件只作为规则链的统一收口点。
    }

}
