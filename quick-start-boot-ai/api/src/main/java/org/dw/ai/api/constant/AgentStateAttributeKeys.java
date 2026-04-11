package org.dw.ai.api.constant;

import java.util.List;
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
     * 作为当前运行逻辑 agentId 的身份属性键，主要用于传递/记录身份元数据。
     * <p>
     * 当前阶段仅声明和收集该值，具体的运行时决策将在后续阶段再用到这一字段的稳定性。
     */
    public static final AttributeKey<String> AGENT_ID =
            AttributeKey.valueOf("agentId", String.class);

    /**
     * 当前运行的 parentAgentId 身份属性键，用于表达“当前 agent 由谁派生/调用”。
     * <p>
     * root agent 场景下该值允许为空。
     */
    public static final AttributeKey<String> PARENT_AGENT_ID =
            AttributeKey.valueOf("parentAgentId", String.class);

    /**
     * 当前运行的 rootAgentId 身份属性键，用于表达“整条 agent 调用链的根身份”。
     * <p>
     * 若业务侧未显式提供，运行态初始化与恢复会默认回退为 agentId。
     */
    public static final AttributeKey<String> ROOT_AGENT_ID =
            AttributeKey.valueOf("rootAgentId", String.class);

    /**
     * 当前运行链的 rootRunId 属性键，用于表达“整条运行链回溯到的最初 run”。
     * <p>
     * 初始化时会设置为请求中传递的 runId，子级 run 会继承这个值，父级缺失时向上回退到自身的 runId。
     */
    public static final AttributeKey<String> ROOT_RUN_ID =
            AttributeKey.valueOf("rootRunId", String.class);

    /**
     * 当前 parent run 等待中的 childRunId。
     */
    public static final AttributeKey<String> WAITING_CHILD_RUN_ID =
            AttributeKey.valueOf("waitingChildRunId", String.class);

    /**
     * 当前 parent run 等待中的 childAgentId。
     */
    public static final AttributeKey<String> WAITING_CHILD_AGENT_ID =
            AttributeKey.valueOf("waitingChildAgentId", String.class);

    /**
     * 当前 parent run 派发 child 的节点 id。
     */
    public static final AttributeKey<String> WAITING_CHILD_DISPATCH_NODE_ID =
            AttributeKey.valueOf("waitingChildDispatchNodeId", String.class);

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

    /**
     * 当前 parent run 等待中的 childRunId 集合。
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final AttributeKey<List<String>> WAITING_CHILD_RUN_IDS =
            (AttributeKey) AttributeKey.valueOf("waitingChildRunIds", List.class);

    /**
     * 当前 parent run 派发 child 时使用的 dispatch group id。
     */
    public static final AttributeKey<String> WAITING_CHILD_DISPATCH_GROUP_ID =
            AttributeKey.valueOf("waitingChildDispatchGroupId", String.class);

}
