package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageMetadataKeys;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolExecutionRecord;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.core.runtime.stream.AssistantMessageAccumulator;
import org.dw.ai.core.runtime.stream.ToolCallAccumulator;
import org.dw.ai.core.runtime.stream.ToolLoopStreamStateMachine;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模型调用与工具循环统一服务。
 */
public class AgentToolLoopService {

    private static final Logger log = LoggerFactory.getLogger(AgentToolLoopService.class);

    private final StreamingModelGateway modelGateway;

    private final AgentStreamPublisher agentStreamPublisher;

    private final AgentToolRegistry agentToolRegistry;

    private final AgentObserver observer;

    private final AgentExecutionOptions options;

    private final AgentRuntimeService runtimeService;

    private final ToolInvocationHandler toolInvocationHandler;

    public AgentToolLoopService(StreamingModelGateway modelGateway,
                                AgentStreamPublisher agentStreamPublisher,
                                AgentToolRegistry agentToolRegistry,
                                AgentObserver observer,
                                AgentExecutionOptions options,
                                AgentRuntimeService runtimeService,
                                ToolInvocationHandler toolInvocationHandler) {
        this.modelGateway = modelGateway;
        this.agentStreamPublisher = agentStreamPublisher;
        this.agentToolRegistry = agentToolRegistry;
        this.observer = observer;
        this.options = options;
        this.runtimeService = runtimeService;
        this.toolInvocationHandler = toolInvocationHandler;
    }

    public void execute(AgentState state) {
        this.runtimeService.markRunning(state, state.getCurrentNodeId());
        int step = state.getToolLoopIteration();
        if (state.hasPendingToolCalls()) {
            executeTools(state, state.snapshotPendingToolCalls());
            if (Boolean.TRUE.equals(state.getAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED))) {
                state.removeAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED);
                return;
            }
            state.clearPendingToolCalls();
            this.runtimeService.markRunning(state, state.getCurrentNodeId());
        }
        ToolLoopModelResult response = invokeModel(state, this.agentToolRegistry.descriptors());
        while (!response.toolCalls().isEmpty()) {
            if (step >= this.options.maxToolIterations()) {
                throw new IllegalStateException("工具循环达到最大迭代次数: " + this.options.maxToolIterations());
            }
            step++;
            state.updateToolLoopIteration(step);
            this.runtimeService.markWaitingTool(state);
            state.appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, "",
                    Map.of(AgentMessageMetadataKeys.TOOL_CALLS, response.toolCalls())));
            state.replacePendingToolCalls(response.toolCalls());
            executeTools(state, state.snapshotPendingToolCalls());
            if (Boolean.TRUE.equals(state.getAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED))) {
                state.removeAttribute(AgentStateAttributeKeys.TOOL_RETURN_DIRECT_COMPLETED);
                return;
            }
            state.clearPendingToolCalls();
            this.runtimeService.markRunning(state, state.getCurrentNodeId());
            response = invokeModel(state, this.agentToolRegistry.descriptors());
        }
        state.resetToolLoopIteration();
        state.updateOutputText(response.text());
        state.appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, response.text()));
    }

    private ToolLoopModelResult invokeModel(AgentState state, Collection<AgentToolDescriptor> tools) {
        String systemPrompt = resolveSystemPrompt(state);
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("messageCount", state.messageCount());
        attributes.put("toolCount", tools.size());
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            attributes.put("systemPrompt", systemPrompt);
        }
        this.observer.observe(new AgentEvent("agent.model.invoke", state.getRunId(), state.getWorkflowId(),
                state.getCurrentNodeId(), LocalDateTime.now(), Map.copyOf(attributes)));

        AssistantMessageAccumulator assistant = new AssistantMessageAccumulator();
        ToolCallAccumulator toolCalls = new ToolCallAccumulator();
        ToolLoopStreamStateMachine machine = new ToolLoopStreamStateMachine(assistant, toolCalls);

        String streamId = AgentIds.newId();
        long[] sequence = new long[]{1L};

        publishAgentStreamEvent(state, streamId, sequence[0]++,
                AgentStreamEventType.MODEL_STREAM_STARTED,
                AgentStreamPayloadType.STATUS,
                "started");

        AggregationSink sink = new AggregationSink(state, streamId, sequence, machine, this.agentStreamPublisher);
        try {
            this.modelGateway.streamChat(new AgentModelChatRequest(systemPrompt, state.snapshotMessages(),
                    List.copyOf(tools), Map.of()), sink);
        } catch (Throwable throwable) {
            sink.onError(throwable);
        }

        if (sink.error != null) {
            publishAgentStreamEvent(state, streamId, sequence[0]++,
                    AgentStreamEventType.MODEL_STREAM_COMPLETED,
                    AgentStreamPayloadType.STATUS,
                    "failed");
            throw new IllegalStateException("模型流式聚合失败", sink.error);
        }
        if (!sink.completed) {
            publishAgentStreamEvent(state, streamId, sequence[0]++,
                    AgentStreamEventType.MODEL_STREAM_COMPLETED,
                    AgentStreamPayloadType.STATUS,
                    "incomplete");
            throw new IllegalStateException("模型流未正常完成：未观察到 onComplete 回调");
        }

        publishAgentStreamEvent(state, streamId, sequence[0]++,
                AgentStreamEventType.MODEL_STREAM_COMPLETED,
                AgentStreamPayloadType.STATUS,
                "completed");

        List<AgentToolCallRequest> completedToolCalls = toolCalls.completedCalls().stream()
                .map(call -> new AgentToolCallRequest(call.toolCallId(), call.toolName(), call.argumentsJson()))
                .toList();
        return new ToolLoopModelResult(assistant.text(), completedToolCalls);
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
            state.appendToolResult(result);
            state.appendMessage(new AgentMessage(AgentMessageRole.TOOL,
                    result.resultJson() == null ? result.errorMessage() : result.resultJson(),
                    Map.of(
                            AgentMessageMetadataKeys.TOOL_CALL_ID, result.toolCallId(),
                            AgentMessageMetadataKeys.TOOL_NAME, result.toolName(),
                            AgentMessageMetadataKeys.TOOL_RESULT, result)));
            AgentToolDescriptor descriptor = this.agentToolRegistry.getDescriptor(result.toolName());
            if (descriptor != null && descriptor.returnDirect() && result.success()) {
                state.clearPendingToolCalls();
                state.resetToolLoopIteration();
                state.updateOutputText(result.resultJson());
                state.appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, result.resultJson()));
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
            state.cacheSystemPrompt(attributePrompt);
            return attributePrompt;
        }
        return null;
    }

    private void publishAgentStreamEvent(AgentState state,
                                         String streamId,
                                         long sequence,
                                         AgentStreamEventType eventType,
                                         AgentStreamPayloadType payloadType,
                                         Object payload) {
        AgentIdentity identity = resolveIdentity(state);
        safePublish(this.agentStreamPublisher, new AgentStreamEvent(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                identity.agentId(),
                identity.parentAgentId(),
                identity.rootAgentId(),
                state.getCurrentNodeId(),
                streamId,
                null,
                sequence,
                eventType,
                payloadType,
                payload,
                LocalDateTime.now()));
    }

    /**
     * 发布边界：事件发布失败不允许中断主流程，但需要可观测。
     */
    private static void safePublish(AgentStreamPublisher publisher, AgentStreamEvent event) {
        if (publisher == null || event == null) {
            return;
        }
        try {
            publisher.publish(event);
        } catch (Throwable throwable) {
            log.warn("Agent 流事件发布失败，已忽略以保证主流程不中断: eventType={}, runId={}, workflowId={}, nodeId={}",
                    event.eventType(), event.runId(), event.workflowId(), event.nodeId(), throwable);
        }
    }

    /**
     * 统一从 AgentState 解析事件身份字段。
     * <p>
     * 优先使用显式身份字段；当显式字段缺失时，使用确定性的兜底规则避免“同一次运行不同发布点身份不一致”。
     */
    private static AgentIdentity resolveIdentity(AgentState state) {
        if (state == null) {
            return new AgentIdentity(null, null, null);
        }
        String agentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.AGENT_ID));

        boolean isFallbackAgentId = false;
        if (agentId == null) {
            // 与运行时身份模型保持一致：显式 AGENT_ID 缺失时，稳定兜底为 agent:<runId>:root
            String runId = normalizeBlank(state.getRunId());
            if (runId != null) {
                agentId = "agent:" + runId + ":root";
                isFallbackAgentId = true;
            }
        }

        /*
         * 发布侧兜底一致性要求：
         * 当 agentId 需要通过兜底生成时，parent/root 必须统一归一为“无父 + root=agentId”，
         * 避免上游把 null 序列化成 "null" 或拼装出半残缺身份，导致不同发布点身份字段不一致。
         */
        if (isFallbackAgentId) {
            return new AgentIdentity(agentId, null, agentId);
        }

        String parentAgentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID));
        String rootAgentId = normalizeBlank(state.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID));
        if (rootAgentId == null) {
            // rootAgentId 缺失时，确保有稳定值，便于串联整条调用链
            rootAgentId = agentId;
        }
        return new AgentIdentity(agentId, parentAgentId, rootAgentId);
    }

    private static String normalizeBlank(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isBlank() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private record AgentIdentity(String agentId, String parentAgentId, String rootAgentId) {
    }

    private record ToolLoopModelResult(String text, List<AgentToolCallRequest> toolCalls) {
    }

    /**
     * 将模型层的流事件同时交给状态机累加，并转换为 Agent 流事件发布出去。
     * <p>
     * 这里选择“边消费边发布”，避免上层只能在模型结束后一次性看到事件。
     */
    private static class AggregationSink implements ModelStreamSink {

        private final AgentState state;
        private final String streamId;
        private final long[] sequence;
        private final ToolLoopStreamStateMachine machine;
        private final AgentStreamPublisher publisher;
        private final Set<String> startedToolCalls = new LinkedHashSet<>();
        private final Set<String> completedToolCalls = new LinkedHashSet<>();

        private Throwable error;
        private volatile boolean completed;

        private AggregationSink(AgentState state,
                                String streamId,
                                long[] sequence,
                                ToolLoopStreamStateMachine machine,
                                AgentStreamPublisher publisher) {
            this.state = state;
            this.streamId = streamId;
            this.sequence = sequence;
            this.machine = machine;
            this.publisher = publisher;
        }

        @Override
        public void onEvent(ModelStreamEvent event) {
            trackToolCallState(event);
            handleAndPublish(event);
        }

        private void handleAndPublish(ModelStreamEvent event) {
            this.machine.onModelEvent(event);
            AgentStreamEventType agentType = toAgentEventType(event == null ? null : event.eventType());
            AgentStreamPayloadType agentPayloadType = toAgentPayloadType(event == null ? null : event.payloadType());
            if (agentType == null || agentPayloadType == null) {
                return;
            }
            AgentIdentity identity = resolveIdentity(state);
            safePublish(this.publisher, new AgentStreamEvent(
                    AgentIds.newId(),
                    state.getRunId(),
                    state.getWorkflowId(),
                    identity.agentId(),
                    identity.parentAgentId(),
                    identity.rootAgentId(),
                    state.getCurrentNodeId(),
                    streamId,
                    null,
                    sequence[0]++,
                    agentType,
                    agentPayloadType,
                    event.payload(),
                    LocalDateTime.now()));
        }

        @Override
        public void onComplete() {
            /*
             * 兜底策略：
             * 部分模型实现可能只发 TOOL_CALL_STARTED/NAME/ARGS，但遗漏 TOOL_CALL_COMPLETED。
             * 为保证工具循环可推进，这里在流完成时对“已开始但未完成”的工具调用合成完成事件。
             */
            synthesizeMissingToolCallCompletions();
            this.completed = true;
        }

        @Override
        public void onError(Throwable throwable) {
            this.error = throwable;
        }

        private void trackToolCallState(ModelStreamEvent event) {
            if (event == null || event.eventType() == null) {
                return;
            }
            if (event.eventType() != ModelStreamEventType.TOOL_CALL_STARTED
                    && event.eventType() != ModelStreamEventType.TOOL_CALL_COMPLETED) {
                return;
            }
            String toolCallId = extractToolCallId(event.payload());
            if (toolCallId == null || toolCallId.isBlank()) {
                return;
            }
            if (event.eventType() == ModelStreamEventType.TOOL_CALL_STARTED) {
                this.startedToolCalls.add(toolCallId);
                return;
            }
            this.completedToolCalls.add(toolCallId);
        }

        private void synthesizeMissingToolCallCompletions() {
            if (this.startedToolCalls.isEmpty()) {
                return;
            }
            for (String toolCallId : this.startedToolCalls) {
                if (this.completedToolCalls.contains(toolCallId)) {
                    continue;
                }
                ModelStreamEvent synthetic = new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_COMPLETED,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", toolCallId),
                        sequence[0]);
                this.completedToolCalls.add(toolCallId);
                handleAndPublish(synthetic);
            }
        }

        private static String extractToolCallId(Object payload) {
            if (payload instanceof Map<?, ?> map) {
                Object toolCallId = map.get("toolCallId");
                return toolCallId == null ? null : String.valueOf(toolCallId);
            }
            return null;
        }

        private static AgentStreamEventType toAgentEventType(ModelStreamEventType type) {
            if (type == null) {
                return null;
            }
            return switch (type) {
                case STREAM_STARTED -> AgentStreamEventType.MODEL_STREAM_STARTED;
                case TEXT_DELTA -> AgentStreamEventType.MODEL_TEXT_DELTA;
                case REASONING_DELTA -> AgentStreamEventType.MODEL_REASONING_DELTA;
                case TOOL_CALL_STARTED -> AgentStreamEventType.MODEL_TOOL_CALL_STARTED;
                case TOOL_CALL_NAME_DELTA -> AgentStreamEventType.MODEL_TOOL_CALL_NAME_DELTA;
                case TOOL_CALL_ARGUMENTS_DELTA -> AgentStreamEventType.MODEL_TOOL_CALL_ARGUMENTS_DELTA;
                case TOOL_CALL_COMPLETED -> AgentStreamEventType.MODEL_TOOL_CALL_COMPLETED;
                case USAGE_UPDATED -> AgentStreamEventType.MODEL_USAGE_UPDATED;
            };
        }

        private static AgentStreamPayloadType toAgentPayloadType(ModelStreamPayloadType type) {
            if (type == null) {
                return null;
            }
            return switch (type) {
                case TEXT_DELTA -> AgentStreamPayloadType.TEXT_DELTA;
                case REASONING_DELTA -> AgentStreamPayloadType.REASONING_DELTA;
                case TOOL_CALL_DELTA -> AgentStreamPayloadType.TOOL_CALL_DELTA;
                case STRUCTURED_JSON_DELTA -> AgentStreamPayloadType.STRUCTURED_JSON_DELTA;
                case USAGE -> AgentStreamPayloadType.USAGE;
            };
        }
    }

}
