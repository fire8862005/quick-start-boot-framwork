package org.dw.ai.api.model;

/**
 * 注册到模型侧的工具定义。
 */
public record AgentToolDescriptor(
        String name,
        String description,
        String inputSchema,
        boolean returnDirect,
        String group,
        AgentToolRiskLevel riskLevel,
        long timeoutMillis,
        boolean idempotent,
        AgentToolApprovalMode approvalMode,
        String approvalMessage) {
}
