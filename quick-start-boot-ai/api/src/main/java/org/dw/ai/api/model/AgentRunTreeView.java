package org.dw.ai.api.model;

import java.util.List;

/**
 * run 树查询视图。
 */
public record AgentRunTreeView(
        AgentRunView root,
        List<AgentRunView> runs,
        List<AgentRunRelationRecord> relations) {
}
