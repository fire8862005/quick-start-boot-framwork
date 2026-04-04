package org.dw.ai.orchestration.liteflow.cmp;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.orchestration.liteflow.AbstractAgentSwitchComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 审批组件。
 */
@LiteflowComponent("agentApprovalCmp")
public class AgentApprovalComponent extends AbstractAgentSwitchComponent {

    @Autowired
    private ApprovalGateway approvalGateway;

    @Override
    protected String doProcessSwitch(AgentFlowContext flowContext) {
        AgentState state = flowContext.getState();
        if (state.getResumeCommand() != null && state.getResumeCommand().approvalDecision() != null) {
            ApprovalDecision decision = state.getResumeCommand().approvalDecision();
            state.setResumeCommand(null);
            state.setPendingApproval(null);
            String approvedTarget = stringAttribute(state, "approvalApprovedTarget", "agentToolLoopCmp");
            String rejectedTarget = stringAttribute(state, "approvalRejectedTarget", "agentFinalizeCmp");
            return decision == ApprovalDecision.APPROVED ? approvedTarget : rejectedTarget;
        }
        ApprovalRequest approvalRequest = new ApprovalRequest(
                org.dw.ai.core.support.AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                stringAttribute(state, "approvalTitle", "审批请求"),
                stringAttribute(state, "approvalMessage", "当前操作需要审批：" + state.getInputText()),
                LocalDateTime.now(),
                Map.of("nodeId", getNodeId()));
        state.setPendingApproval(approvalRequest);
        this.approvalGateway.submit(approvalRequest);
        throw new AgentInterruptException(InterruptType.APPROVAL, approvalRequest.message(), approvalRequest);
    }

    private String stringAttribute(AgentState state, String key, String defaultValue) {
        String value = state.getAttribute(key, String.class);
        return StringUtils.hasText(value) ? value : defaultValue;
    }

}
