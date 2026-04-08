package org.dw.ai.api.constant;

/**
 * AgentRequest 的附加身份元数据键。
 * <p>
 * 目前仅声明这些字段，后续会用作运行时校验和关联数据时的稳定键，避免和业务侧自定义 attributes 混用。
 */
public final class AgentRequestMetadataKeys {

    /**
     * 预留的 runId 身份字段（SSE 链路注入，用于后续运行时关联）。
     * <p>
     * 目前由框架持有并汇总，业务侧无需主动设置，后续若需复用再由运行时逻辑明确解释。
     */
    public static final String INTERNAL_RUN_ID = "quickAi.internalRunId";

    /**
     * 可选显式提供的 agentId 身份字段，用于未来的运行时归属判断。
     * <p>
     * 目前仅记录该元数据以保证传输一致性，实际归属逻辑将在后续版本的运行时中使用。
     */
    public static final String AGENT_ID = "quickAi.agentId";

    /**
     * 可选显式提供的 parentAgentId 身份字段，用于表达“当前 agent 由谁派生/调用”。
     * <p>
     * root agent 场景下该值通常为空。
     */
    public static final String PARENT_AGENT_ID = "quickAi.parentAgentId";

    /**
     * 可选显式提供的 rootAgentId 身份字段，用于表达“整条 agent 调用链的根身份”。
     * <p>
     * 若未提供，运行时会默认回退为 agentId。
     */
    public static final String ROOT_AGENT_ID = "quickAi.rootAgentId";

    private AgentRequestMetadataKeys() {
    }

}
