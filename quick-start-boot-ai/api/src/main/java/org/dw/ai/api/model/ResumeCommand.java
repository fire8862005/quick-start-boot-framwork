package org.dw.ai.api.model;

import java.util.Map;

/**
 * 工作流恢复命令。
 */
public record ResumeCommand(
        ResumeCommandType type,
        ApprovalDecision approvalDecision,
        Map<String, Object> payload) {

    public static ResumeCommand manual(Map<String, Object> payload) {
        return new ResumeCommand(ResumeCommandType.MANUAL, null, payload);
    }

    public static ResumeCommand approval(ApprovalDecision decision, Map<String, Object> payload) {
        return new ResumeCommand(ResumeCommandType.APPROVAL, decision, payload);
    }

}
