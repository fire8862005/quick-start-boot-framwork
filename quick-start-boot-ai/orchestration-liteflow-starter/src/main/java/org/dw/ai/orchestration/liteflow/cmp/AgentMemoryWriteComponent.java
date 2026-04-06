package org.dw.ai.orchestration.liteflow.cmp;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.core.memory.AgentMemoryPolicyRegistry;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;

import com.yomahub.liteflow.annotation.LiteflowComponent;

/**
 * 内置长期记忆写入组件。
 */
@LiteflowComponent("agentMemoryWriteCmp")
public class AgentMemoryWriteComponent extends AbstractAgentNodeComponent {

    @Autowired
    private AgentMemoryPolicyRegistry agentMemoryPolicyRegistry;

    @Autowired
    private AgentMemoryStore agentMemoryStore;

    @Autowired
    private ModelGateway modelGateway;

    @Override
    protected void doProcess(AgentFlowContext flowContext) {
        AgentState state = flowContext.getState();
        String policyName = state.getAttribute(AgentStateAttributeKeys.MEMORY_POLICY_NAME);
        AgentMemoryPolicyProvider provider = StringUtils.hasText(policyName)
                ? this.agentMemoryPolicyRegistry.getByName(policyName)
                : this.agentMemoryPolicyRegistry.getDefault();
        if (provider == null) {
            return;
        }
        List<AgentMemoryCandidate> candidates = provider.extract(state, this.modelGateway);
        List<AgentMemoryRecord> records = candidates.stream()
                .map(candidate -> new AgentMemoryRecord(
                        AgentIds.newId(),
                        state.getOwnerId(),
                        state.getSessionId(),
                        candidate.content(),
                        candidate.memoryType(),
                        candidate.importance(),
                        LocalDateTime.now(),
                        Map.of()))
                .toList();
        if (!records.isEmpty()) {
            this.agentMemoryStore.save(records);
        }
    }

}
