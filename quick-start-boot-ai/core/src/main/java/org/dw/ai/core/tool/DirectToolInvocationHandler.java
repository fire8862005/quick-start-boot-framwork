package org.dw.ai.core.tool;

import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolExecutionContext;

/**
 * 默认直接调用实现，不附加额外治理逻辑。
 */
public class DirectToolInvocationHandler implements ToolInvocationHandler {

    @Override
    public AgentToolCallResult execute(AgentState state,
                                       AgentToolRegistry registry,
                                       AgentToolCallRequest request,
                                       AgentToolExecutionContext context) {
        return registry.execute(request, context);
    }

}
