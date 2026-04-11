package org.dw.ai.api.constant;

/**
 * 子 Agent 执行请求的路由元数据键。
 */
public final class AgentChildExecutionMetadataKeys {

    /**
     * 路由节点 ID。
     */
    public static final String ROUTE_NODE_ID = "quickAi.child.routeNodeId";

    /**
     * 路由分支键。
     */
    public static final String ROUTE_KEY = "quickAi.child.routeKey";

    /**
     * 专家类型标记。
     */
    public static final String SPECIALIST_KIND = "quickAi.child.specialistKind";

    private AgentChildExecutionMetadataKeys() {
    }
}
