package org.dw.ai.orchestration.liteflow.cmp;

import java.util.stream.Collectors;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置系统提示词组件。
 */
@LiteflowComponent("agentPromptCmp")
public class AgentPromptComponent extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState state = flowContext.getState();
        String systemPrompt = state.getAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT);
        if (systemPrompt == null || systemPrompt.isBlank()) {
            systemPrompt = """
                    你是 quick-start-boot-ai 的默认 Agent 组件。
                    请使用中文回答。
                    如果有工具可以提供更确定的结果，请优先使用工具。
                    """;
        }
        if (!state.getRetrievedMemories().isEmpty()) {
            String memoryPrompt = state.getRetrievedMemories().stream()
                    .map(item -> "- " + item.content())
                    .collect(Collectors.joining("\n"));
            systemPrompt = systemPrompt + "\n以下是和当前用户相关的长期记忆，仅在必要时使用：\n" + memoryPrompt;
        }
        state.setSystemPrompt(systemPrompt);
    }

}
