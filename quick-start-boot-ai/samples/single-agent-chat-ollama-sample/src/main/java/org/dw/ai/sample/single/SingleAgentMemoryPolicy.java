package org.dw.ai.sample.single;

import java.util.List;

import org.dw.ai.api.annotation.AgentMemoryPolicy;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.ModelGateway;
import org.springframework.stereotype.Component;

/**
 * 单 Agent 样例的记忆提炼策略。
 */
@Component
@AgentMemoryPolicy("single-agent-memory")
public class SingleAgentMemoryPolicy implements AgentMemoryPolicyProvider {

    @Override
    public List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway) {
        if (state.getInputText() != null && state.getInputText().contains("以后")) {
            return List.of(new AgentMemoryCandidate("用户偏好：" + state.getInputText(), "preference", 7));
        }
        return List.of();
    }

}
