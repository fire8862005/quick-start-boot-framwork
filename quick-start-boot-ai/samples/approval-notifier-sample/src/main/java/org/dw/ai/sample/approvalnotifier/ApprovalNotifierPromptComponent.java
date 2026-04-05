package org.dw.ai.sample.approvalnotifier;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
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
        flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, """
                你是审批通知样例助手。
                请使用中文回答。
                审批通过后请调用 createApprovalTodo。
                """);
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_TITLE, "多渠道审批通知演示");
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_MESSAGE, "即将创建审批待办，请确认是否继续：" + flowContext.getState().getInputText());
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_APPROVED_TARGET, "agentToolLoopCmp");
        flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_REJECTED_TARGET, "agentFinalizeCmp");
    }

}
