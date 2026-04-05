package org.dw.ai.api.constant;

import java.util.Map;

import quick.start.boot.core.attribute.AttributeKey;

/**
 * AgentState 统一属性键。
 * <p>
 * 这些键用于替代散落在各处的裸字符串，避免拼写错误和类型转换不一致。
 */
public final class AgentStateAttributeKeys {

    private AgentStateAttributeKeys() {
    }

    /**
     * 业务节点写入的系统提示词模板。
     */
    public static final AttributeKey<String> SYSTEM_PROMPT =
            AttributeKey.valueOf("systemPrompt", String.class);

    /**
     * 原始请求附加属性。
     */
    @SuppressWarnings("unchecked")
    public static final AttributeKey<Map<String, Object>> REQUEST_ATTRIBUTES =
            AttributeKey.valueOf("requestAttributes", value -> value == null ? null : (Map<String, Object>) value);

    /**
     * 审批标题。
     */
    public static final AttributeKey<String> APPROVAL_TITLE =
            AttributeKey.valueOf("approvalTitle", String.class);

    /**
     * 审批说明。
     */
    public static final AttributeKey<String> APPROVAL_MESSAGE =
            AttributeKey.valueOf("approvalMessage", String.class);

    /**
     * 审批通过后的目标节点。
     */
    public static final AttributeKey<String> APPROVAL_APPROVED_TARGET =
            AttributeKey.valueOf("approvalApprovedTarget", String.class);

    /**
     * 审批拒绝后的目标节点。
     */
    public static final AttributeKey<String> APPROVAL_REJECTED_TARGET =
            AttributeKey.valueOf("approvalRejectedTarget", String.class);

    /**
     * 最近一次工具治理摘要。
     */
    public static final AttributeKey<String> LAST_TOOL_GOVERNANCE =
            AttributeKey.valueOf("lastToolGovernance", String.class);

    /**
     * 指定工具的审批放行标记。
     *
     * @param toolName 工具名
     * @return 布尔类型属性键
     */
    public static AttributeKey<Boolean> toolApprovalGranted(String toolName) {
        return AttributeKey.valueOf("toolApprovalGranted:" + toolName, Boolean.class);
    }

}
