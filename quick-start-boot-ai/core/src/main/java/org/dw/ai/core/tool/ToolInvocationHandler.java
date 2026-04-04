package org.dw.ai.core.tool;

import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolExecutionContext;

/**
 * 工具调用处理器，用于在真正执行前后施加治理策略。
 */
public interface ToolInvocationHandler {

    /**
     * 执行一次工具调用。
     *
     * @param state 当前 Agent 状态
     * @param registry 工具注册表
     * @param request 工具调用请求
     * @param context 工具执行上下文
     * @return 工具调用结果
     */
    AgentToolCallResult execute(AgentState state,
                                AgentToolRegistry registry,
                                AgentToolCallRequest request,
                                AgentToolExecutionContext context);

}
