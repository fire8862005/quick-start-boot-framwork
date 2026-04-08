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

    private AgentRequestMetadataKeys() {
    }

}
