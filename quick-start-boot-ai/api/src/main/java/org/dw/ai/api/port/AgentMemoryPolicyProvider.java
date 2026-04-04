package org.dw.ai.api.port;

import java.util.List;

import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentState;

/**
 * 长期记忆提炼策略。
 */
public interface AgentMemoryPolicyProvider {

    /**
     * 从当前状态中提取适合长期保存的记忆候选。
     *
     * @param state 当前工作流状态
     * @param modelGateway 模型能力端口
     * @return 候选记忆列表
     */
    List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway);

}
