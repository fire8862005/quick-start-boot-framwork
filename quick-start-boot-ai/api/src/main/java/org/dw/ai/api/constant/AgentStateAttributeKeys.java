package org.dw.ai.api.constant;

import java.util.Map;

import org.dw.ai.api.model.ApprovalDecision;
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
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final AttributeKey<Map<String, Object>> REQUEST_ATTRIBUTES =
            (AttributeKey) AttributeKey.valueOf("requestAttributes", Map.class);

    /**
     * 当前运行所归属的逻辑 agentId。
     * <p>
     * 若调用方显式提供，则运行时事件优先使用该值；否则再回退到默认来源。
     */
    public static final AttributeKey<String> AGENT_ID =
            AttributeKey.valueOf("agentId", String.class);

    /**
     * 当前 agent 对应的父 agentId。
     * <p>
     * 父 agentId 有助于多层任务链的上下游追踪，若不存在父 agent 则保持 {@code null}。
     */
    public static final AttributeKey<String> PARENT_AGENT_ID =
            AttributeKey.valueOf("parentAgentId", String.class);

    /**
     * 当前 agent 运行链所归属的根 agent。
     * <p>
     * 默认与 agentId 相同，指向整条运行的最初发起者。
     */
    public static final AttributeKey<String> ROOT_AGENT_ID =
            AttributeKey.valueOf("rootAgentId", String.class);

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
     * 指定长期记忆策略名称。
     */
    public static final AttributeKey<String> MEMORY_POLICY_NAME =
            AttributeKey.valueOf("memoryPolicyName", String.class);

    /**
     * 当前 tool loop 是否已经命中了 returnDirect，命中后不再继续回问模型。
     */
    public static final AttributeKey<Boolean> TOOL_RETURN_DIRECT_COMPLETED =
            AttributeKey.valueOf("toolReturnDirectCompleted", Boolean.class);

    /**
     * 指定工具调用的审批放行标记。
     *
     * @param toolCallId 工具调用 id
     * @return 布尔类型属性键
     */
    public static AttributeKey<Boolean> toolApprovalGranted(String toolCallId) {
        return AttributeKey.valueOf("toolApprovalGranted:" + toolCallId, Boolean.class);
    }

    /**
     * 指定工具调用的审批结论。
     *
     * @param toolCallId 工具调用 id
     * @return 审批结论属性键
     */
    public static AttributeKey<ApprovalDecision> toolApprovalDecision(String toolCallId) {
        return AttributeKey.valueOf("toolApprovalDecision:" + toolCallId, ApprovalDecision.class);
    }

    /**
     * IF 节点上次执行的布尔结果。
     *
     * @param nodeId 节点 id
     * @return 布尔结果属性键
     */
    public static AttributeKey<Boolean> ifRoute(String nodeId) {
        return AttributeKey.valueOf("ifRoute:" + nodeId, Boolean.class);
    }

    /**
     * SWITCH 节点上次执行的目标分支。
     *
     * @param nodeId 节点 id
     * @return 分支结果属性键
     */
    public static AttributeKey<String> switchRoute(String nodeId) {
        return AttributeKey.valueOf("switchRoute:" + nodeId, String.class);
    }

}
