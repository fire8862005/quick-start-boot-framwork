package org.dw.ai.orchestration.liteflow;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.InterruptType;

/**
 * LiteFlow 链路内部统一使用的中断异常。
 */
public class AgentInterruptException extends RuntimeException {

    private final InterruptType interruptType;

    private final ApprovalRequest approvalRequest;

    public AgentInterruptException(InterruptType interruptType, String reason, ApprovalRequest approvalRequest) {
        super(reason);
        this.interruptType = interruptType;
        this.approvalRequest = approvalRequest;
    }

    public InterruptType getInterruptType() {
        return interruptType;
    }

    public ApprovalRequest getApprovalRequest() {
        return approvalRequest;
    }

}
