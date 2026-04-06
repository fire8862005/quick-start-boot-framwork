package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageMetadataKeys;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.ToolInvocationHandler;

/**
 * 模型调用与工具循环统一服务。
 */
public class AgentToolLoopService {

    private final ModelGateway modelGateway;

    private final AgentToolRegistry agentToolRegistry;

    private final AgentObserver observer;

    private final AgentExecutionOptions options;

    private final AgentRuntimeService runtimeService;

    private final ToolInvocationHandler toolInvocationHandler;

    public AgentToolLoopService(ModelGateway modelGateway,
                                AgentToolRegistry agentToolRegistry,
                                AgentObserver observer,
                                AgentExecutionOptions options,
                                AgentRuntimeService runtimeService,
                                ToolInvocationHandler toolInvocationHandler) {
        this.modelGateway = modelGateway;
        this.agentToolRegistry = agentToolRegistry;
        this.observer = observer;
        this.options = options;
        this.runtimeService = runtimeService;
        this.toolInvocationHandler = toolInvocationHandler;
    }

    public void execute(AgentState state) {
        this.runtimeService.markRunning(state, state.getCurrentNodeId());
        int step = state.getToolLoopIteration();
        if (!state.getPendingToolCalls().isEmpty()) {
            executeTools(state, List.copyOf(state.getPendingToolCalls()));
            if (Boolean.TRUE.equals(state.getAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED))) {
                state.removeAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED);
                return;
            }
            state.clearPendingToolCalls();
            this.runtimeService.markRunning(state, state.getCurrentNodeId());
        }
        AgentModelChatResponse response = invokeModel(state, this.agentToolRegistry.descriptors());
        while (response.hasToolCalls()) {
            if (step >= this.options.maxToolIterations()) {
                throw new IllegalStateException("工具循环达到最大迭代次数: " + this.options.maxToolIterations());
            }
            step++;
            state.setToolLoopIteration(step);
            this.runtimeService.markWaitingTool(state);
            state.getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT, "",
                    Map.of(AgentMessageMetadataKeys.TOOL_CALLS, response.toolCalls())));
            state.replacePendingToolCalls(response.toolCalls());
            executeTools(state, List.copyOf(state.getPendingToolCalls()));
            if (Boolean.TRUE.equals(state.getAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED))) {
                state.removeAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED);
                return;
            }
            state.clearPendingToolCalls();
            this.runtimeService.markRunning(state, state.getCurrentNodeId());
            response = invokeModel(state, this.agentToolRegistry.descriptors());
        }
        state.setToolLoopIteration(0);
        state.setOutputText(response.text());
        state.getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT, response.text()));
    }

    private AgentModelChatResponse invokeModel(AgentState state, Collection<AgentToolDescriptor> tools) {
        String systemPrompt = resolveSystemPrompt(state);
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("messageCount", state.getMessages().size());
        attributes.put("toolCount", tools.size());
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            attributes.put("systemPrompt", systemPrompt);
        }
        this.observer.observe(new AgentEvent("agent.model.invoke", state.getRunId(), state.getWorkflowId(),
                state.getCurrentNodeId(), LocalDateTime.now(), Map.copyOf(attributes)));
        return this.modelGateway.chat(new AgentModelChatRequest(systemPrompt, List.copyOf(state.getMessages()),
                List.copyOf(tools), Map.of()));
    }

    private void executeTools(AgentState state, List<AgentToolCallRequest> toolCalls) {
        for (int i = 0; i < toolCalls.size(); i++) {
            AgentToolCallRequest toolCall = toolCalls.get(i);
            state.replacePendingToolCalls(toolCalls.subList(i, toolCalls.size()));
            LocalDateTime startedAt = LocalDateTime.now();
            this.observer.observe(new AgentEvent("agent.tool.started", state.getRunId(), state.getWorkflowId(),
                    state.getCurrentNodeId(), LocalDateTime.now(),
                    Map.of("toolName", toolCall.toolName(), "toolCallId", toolCall.id())));
            AgentToolCallResult result = this.toolInvocationHandler.execute(state, this.agentToolRegistry, toolCall,
                    new AgentToolExecutionContext(state.getRunId(), state.getWorkflowId(), state.getOwnerId(),
                            state.getSessionId(), state.getCurrentNodeId()));
            this.runtimeService.saveToolExecution(new AgentToolExecutionRecord(
                    AgentIds.newId(), state.getRunId(), state.getCurrentNodeId(), result.toolCallId(), result.toolName(),
                    toolCall.argumentsJson(), result.success(), result.resultJson(), result.errorMessage(), startedAt, LocalDateTime.now()));
            this.observer.observe(new AgentEvent("agent.tool.executed", state.getRunId(), state.getWorkflowId(),
                    state.getCurrentNodeId(), LocalDateTime.now(),
                    Map.of("toolName", result.toolName(), "success", result.success())));
            state.getToolResults().add(result);
            state.getMessages().add(new AgentMessage(AgentMessageRole.TOOL,
                    result.resultJson() == null ? result.errorMessage() : result.resultJson(),
                    Map.of(
                            AgentMessageMetadataKeys.TOOL_CALL_ID, result.toolCallId(),
                            AgentMessageMetadataKeys.TOOL_NAME, result.toolName(),
                            AgentMessageMetadataKeys.TOOL_RESULT, result)));
            AgentToolDescriptor descriptor = this.agentToolRegistry.getDescriptor(result.toolName());
            if (descriptor != null && descriptor.returnDirect() && result.success()) {
                state.clearPendingToolCalls();
                state.setToolLoopIteration(0);
                state.setOutputText(result.resultJson());
                state.getMessages().add(new AgentMessage(AgentMessageRole.ASSISTANT, result.resultJson()));
                state.putAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED, Boolean.TRUE);
                return;
            }
        }
        state.clearPendingToolCalls();
    }

    /**
     * 兼容两种提示词写法：
     * 1. 显式写入 state.systemPrompt
     * 2. 在自定义节点里通过 attributes["systemPrompt"] 传递
     */
    private String resolveSystemPrompt(AgentState state) {
        String systemPrompt = state.getSystemPrompt();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            return systemPrompt;
        }
        String attributePrompt = state.getAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT);
        if (attributePrompt != null && !attributePrompt.isBlank()) {
            state.setSystemPrompt(attributePrompt);
            return attributePrompt;
        }
        return null;
    }

}
