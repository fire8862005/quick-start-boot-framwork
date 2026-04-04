package org.dw.ai.sample.approval;

import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 审批待办样例的业务提示词节点。
 */
@LiteflowComponent("approvalPromptCmp")
public class ApprovalPromptComponent extends AbstractAgentNodeComponent {

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        flowContext.getState().putAttribute("systemPrompt", """
                你是一个待办助手。
                请使用中文回答。
                当用户要求创建待办时，请调用 createTodo。
                在 createTodo 之前必须先经过审批。
                """);
        flowContext.getState().putAttribute("approvalTitle", "创建待办审批");
        flowContext.getState().putAttribute("approvalMessage", "即将为用户创建待办，请确认是否继续：" + flowContext.getState().getInputText());
        flowContext.getState().putAttribute("approvalApprovedTarget", "agentToolLoopCmp");
        flowContext.getState().putAttribute("approvalRejectedTarget", "agentFinalizeCmp");
    }

}
