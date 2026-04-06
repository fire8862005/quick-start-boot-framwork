package org.dw.ai.api.exception;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.InterruptType;

/**
 * Agent 核心运行时可抛出的中断信号。
 * <p>
 * 这个异常不依赖具体编排引擎，方便 tool/runtime/core 层先表达
 * “当前执行需要中断并等待外部动作”，再由上层编排适配器转换成自己的中断机制。
 */
public class AgentExecutionInterruptException extends RuntimeException {

    private final InterruptType interruptType;

    private final ApprovalRequest approvalRequest;

    public AgentExecutionInterruptException(InterruptType interruptType, String reason, ApprovalRequest approvalRequest) {
        super(reason);
        this.interruptType = interruptType;
        this.approvalRequest = approvalRequest;
    }

    public InterruptType getInterruptType() {
        return this.interruptType;
    }

    public ApprovalRequest getApprovalRequest() {
        return this.approvalRequest;
    }

}
