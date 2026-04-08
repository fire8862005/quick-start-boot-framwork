package org.dw.ai.api.constant;

/**
 * AgentRequest 附加属性键。
 * <p>
 * 这里主要承载框架内部保留字段，避免和业务侧自定义 attributes 混用。
 */
public final class AgentRequestMetadataKeys {

    /**
     * 框架内部为 SSE 链路注入的 runId。
     * <p>
     * 业务侧不应主动设置这个字段，Web 模板入口也会显式过滤外部同名属性。
     */
    public static final String INTERNAL_RUN_ID = "quickAi.internalRunId";

    /**
     * 调用方可选显式指定的 agentId。
     * <p>
     * 当业务侧已经知道当前事件应归属哪个逻辑 agent 时，可以通过该字段传入。
     * 若未指定，运行时仍会按既有回退策略生成 agentId。
     */
    public static final String AGENT_ID = "quickAi.agentId";

    /**
     * 显式指定的父 agentId。
     * <p>
     * 如果当前事件属于某个更高级 agent 所发出的子任务，可以通过此字段传入父 agentId。
     * 框架将在恢复和事件发布时保留该值，方便追踪上下游关系。
     */
    public static final String PARENT_AGENT_ID = "quickAi.parentAgentId";

    /**
     * 显式指定的根 agentId。
     * <p>
     * 该值用于指向最初发起整条运行链路的 agent，默认与 agentId 相同。
     */
    public static final String ROOT_AGENT_ID = "quickAi.rootAgentId";

    private AgentRequestMetadataKeys() {
    }

}
