package org.dw.ai.core.runtime;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 统一的子 agent 身份分配器。
 */
public class AgentIdentityAllocator {

    private final ConcurrentMap<String, AtomicInteger> childCounters = new ConcurrentHashMap<>();

    /**
     * 基于父级上下文为子 agent 分配稳定身份。
     *
     * @param runId 当前 runId
     * @param parentAgentId 直接父级 agentId
     * @param rootAgentId 根 agentId
     * @param agentRole 子 agent 角色名
     * @return 分配后的身份对象
     */
    public AllocatedIdentity allocateChild(String runId,
                                           String parentAgentId,
                                           String rootAgentId,
                                           String agentRole) {
        String effectiveRunId = normalizeText(runId);
        String normalizedRole = normalizeRole(agentRole);
        int sequence = this.childCounters
                .computeIfAbsent(effectiveRunId + ":" + normalizedRole, key -> new AtomicInteger())
                .incrementAndGet();
        return new AllocatedIdentity(
                "agent:" + effectiveRunId + ":" + normalizedRole + "-" + sequence,
                normalizeText(parentAgentId),
                normalizeText(rootAgentId));
    }

    private String normalizeRole(String agentRole) {
        String normalized = normalizeText(agentRole);
        if (normalized == null) {
            return "child";
        }
        return normalized.toLowerCase().replace(' ', '-');
    }

    private String normalizeText(String text) {
        if (text == null) {
            return null;
        }
        String normalized = text.trim();
        if (normalized.isBlank() || "null".equalsIgnoreCase(normalized)) {
            return null;
        }
        return normalized;
    }

    /**
     * 分配后的子 agent 身份。
     *
     * @param agentId 子 agent 自身身份
     * @param parentAgentId 直接父级身份
     * @param rootAgentId 根身份
     */
    public record AllocatedIdentity(String agentId, String parentAgentId, String rootAgentId) {
    }
}
