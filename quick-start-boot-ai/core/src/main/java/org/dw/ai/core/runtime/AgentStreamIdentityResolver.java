package org.dw.ai.core.runtime;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentState;

/**
 * 统一解析 Agent 流事件身份，避免多个发布点各自维护一套兜底规则。
 */
public final class AgentStreamIdentityResolver {

    private AgentStreamIdentityResolver() {
    }

    /**
     * 从运行态中解析事件身份。
     *
     * <p>
     * 规则：
     * 1. 每个字段都先独立归一化（`null` / 空白 / 字面量 `null` 都视为缺省）
     * 2. `agentId` 缺失时回退为 `agent:<runId>:root`
     * 3. `parentAgentId` 缺失时保持 `null`
     * 4. `rootAgentId` 缺失时回退为最终生效的 `agentId`
     *
     * @param state 当前运行态
     * @return 解析后的身份对象
     */
    public static AgentIdentity resolve(AgentState state) {
        if (state == null) {
            return new AgentIdentity(null, null, null);
        }
        String agentId = normalize(state.getAttribute(AgentStateAttributeKeys.AGENT_ID));
        if (agentId == null) {
            String runId = normalize(state.getRunId());
            if (runId != null) {
                agentId = "agent:" + runId + ":root";
            }
        }
        String parentAgentId = normalize(state.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID));
        String rootAgentId = normalize(state.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID));
        if (rootAgentId == null) {
            rootAgentId = agentId;
        }
        return new AgentIdentity(agentId, parentAgentId, rootAgentId);
    }

    static String normalize(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isBlank() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    /**
     * 事件身份值对象。
     *
     * @param agentId 当前事件所属 agent
     * @param parentAgentId 直接父级 agent
     * @param rootAgentId 整条调用链根 agent
     */
    public record AgentIdentity(String agentId, String parentAgentId, String rootAgentId) {
    }
}
