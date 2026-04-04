package org.dw.ai.sample.approvalnotifier;

import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 审批通知聚合样例的提示词与审批元数据节点。
 */
@LiteflowComponent("approvalNotifierPromptCmp")
public class ApprovalNotifierPromptComponent extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute("systemPrompt", """
                你是审批通知样例助手。
                请使用中文回答。
                审批通过后请调用 createApprovalTodo。
                """);
        flowContext.getState().putAttribute("approvalTitle", "多渠道审批通知演示");
        flowContext.getState().putAttribute("approvalMessage", "即将创建审批待办，请确认是否继续：" + flowContext.getState().getInputText());
        flowContext.getState().putAttribute("approvalApprovedTarget", "agentToolLoopCmp");
        flowContext.getState().putAttribute("approvalRejectedTarget", "agentFinalizeCmp");
    }

}
