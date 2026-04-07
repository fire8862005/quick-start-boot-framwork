package org.dw.ai.web.dto;

import java.util.Map;

import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.model.ResumeCommandType;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 恢复运行请求。
 */
public record ResumeRunRequest(
        @NotNull ResumeCommandType type,
        String approvalDecision,
        Map<String, Object> payload) {

    @AssertTrue(message = "当 type=APPROVAL 时，approvalDecision 必须是 APPROVED 或 REJECTED")
    public boolean isApprovalDecisionValid() {
        if (this.type != ResumeCommandType.APPROVAL) {
            return true;
        }
        if (this.approvalDecision == null || this.approvalDecision.isBlank()) {
            return false;
        }
        try {
            ApprovalDecision.valueOf(this.approvalDecision);
            return true;
        }
        catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public ResumeCommand toCommand() {
        if (this.type == ResumeCommandType.APPROVAL) {
            return ResumeCommand.approval(ApprovalDecision.valueOf(this.approvalDecision),
                    this.payload == null ? Map.of() : this.payload);
        }
        return ResumeCommand.manual(this.payload == null ? Map.of() : this.payload);
    }

}
