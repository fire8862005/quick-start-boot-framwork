package org.dw.ai.api.constant;

/**
 * 审批请求 metadata 统一键。
 */
public final class ApprovalMetadataKeys {

    private ApprovalMetadataKeys() {
    }

    /**
     * 审批类型。
     */
    public static final String APPROVAL_KIND = "approvalKind";

    /**
     * 工具审批类型标记。
     */
    public static final String APPROVAL_KIND_TOOL = "tool";

    /**
     * 工具名称。
     */
    public static final String TOOL_NAME = "toolName";

    /**
     * 工具调用 id。
     */
    public static final String TOOL_CALL_ID = "toolCallId";

}
