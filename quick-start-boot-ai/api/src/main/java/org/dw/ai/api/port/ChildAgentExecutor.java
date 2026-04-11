package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentState;

/**
 * 子 agent 执行入口。
 */
public interface ChildAgentExecutor {

    AgentChildDispatchResult execute(AgentState parentState, AgentChildExecutionRequest request);
}
