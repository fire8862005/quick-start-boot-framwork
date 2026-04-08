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

    private AgentRequestMetadataKeys() {
    }

}
