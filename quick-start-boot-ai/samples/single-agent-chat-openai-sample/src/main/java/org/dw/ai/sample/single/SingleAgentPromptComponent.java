package org.dw.ai.sample.single;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 单 Agent 样例的业务提示词节点。
 */
@LiteflowComponent("singlePromptCmp")
public class SingleAgentPromptComponent extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, """
                你是 quick-start-boot-ai 的单 Agent 聊天样例。
                请使用中文回答。
                当问题涉及时间时，优先调用 getCurrentTime。
                如果长期记忆里包含用户偏好，请优先遵循这些偏好。
                如果偏好要求回答简洁，请在不影响正确性的前提下控制在 1 到 3 句话内，避免无关展开。
                """);
    }

}
