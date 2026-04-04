package org.dw.ai.sample.single;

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
        flowContext.getState().putAttribute("systemPrompt", """
                你是 quick-start-boot-ai 的单 Agent 聊天样例。
                请使用中文回答。
                当问题涉及时间时，优先调用 getCurrentTime。
                如果长期记忆里有和当前问题相关的偏好，请在回答时考虑它们。
                """);
    }

}
