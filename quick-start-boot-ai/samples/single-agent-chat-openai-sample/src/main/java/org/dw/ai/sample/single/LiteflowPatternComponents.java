package org.dw.ai.sample.single;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.orchestration.liteflow.AbstractAgentIfComponent;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AbstractAgentSwitchComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * LiteFlow 样例模式组件。
 */
public class LiteflowPatternComponents {

    private static final AttributeKey<String> TONE_DATA_KEY =
            AttributeKey.valueOf("singleAgent.tone", String.class);

    private static final AttributeKey<String> AUDIENCE_DATA_KEY =
            AttributeKey.valueOf("singleAgent.audience", String.class);

    @LiteflowComponent("ifNeedToolCmp")
    public static class IfNeedToolCmp extends AbstractAgentIfComponent {

        @Override
        protected boolean doProcessIf(AgentFlowContext flowContext) {
            String input = flowContext.getState().getInputText();
            return input != null && (input.contains("时间") || input.contains("几点"));
        }
    }

    @LiteflowComponent("directReplyCmp")
    public static class DirectReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().setOutputText("这是一个不需要调用工具的直接回复样例。");
            flowContext.getState().getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT,
                    "这是一个不需要调用工具的直接回复样例。"));
        }
    }

    @LiteflowComponent("intentSwitchCmp")
    public static class IntentSwitchCmp extends AbstractAgentSwitchComponent {

        @Override
        protected String doProcessSwitch(AgentFlowContext flowContext) {
            String input = flowContext.getState().getInputText();
            if (input != null && input.contains("时间")) {
                return "timeSubChain";
            }
            if (input != null && input.contains("待办")) {
                return "todoSubChain";
            }
            return "directReplySubChain";
        }
    }

    @LiteflowComponent("timeSubPromptCmp")
    public static class TimeSubPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "这是时间子链，请优先调用 getCurrentTime。");
        }
    }

    @LiteflowComponent("todoSubPromptCmp")
    public static class TodoSubPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "这是待办子链，请根据需要调用业务工具。");
        }
    }

    @LiteflowComponent("parallelToneCmp")
    public static class ParallelToneCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.setData(TONE_DATA_KEY, "回答风格：简洁");
        }
    }

    @LiteflowComponent("parallelAudienceCmp")
    public static class ParallelAudienceCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.setData(AUDIENCE_DATA_KEY, "面向首次接入 AI 骨架的 Spring Boot 开发者");
        }
    }

    @LiteflowComponent("mergePromptCmp")
    public static class MergePromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String tone = flowContext.getData(TONE_DATA_KEY);
            String audience = flowContext.getData(AUDIENCE_DATA_KEY);
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT,
                    (tone == null ? "" : tone + "\n") + (audience == null ? "" : audience));
        }
    }

    @LiteflowComponent("subchainPromptCmp")
    public static class SubchainPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "这是子链路复用样例，请根据上下文回答。");
        }
    }

}
