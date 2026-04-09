package org.dw.ai.model.ollama;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;

import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageMetadataKeys;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.core.runtime.stream.AssistantMessageAccumulator;
import org.dw.ai.core.runtime.stream.ToolCallAccumulator;
import org.dw.ai.core.runtime.stream.ToolLoopStreamStateMachine;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.lang.Nullable;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;
import quick.start.boot.json.api.JsonOperations;

/**
 * 基于 Spring AI 的 Ollama 模型适配器。
 */
public class SpringAiOllamaModelGateway implements ModelGateway, StreamingModelGateway {

    private final OllamaChatModel chatModel;

    @Nullable
    private final EmbeddingModel embeddingModel;

    private final JsonOperations jsonOperations;

    public SpringAiOllamaModelGateway(OllamaChatModel chatModel, @Nullable EmbeddingModel embeddingModel, JsonOperations jsonOperations) {
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.jsonOperations = jsonOperations;
    }

    @Override
    public AgentModelChatResponse chat(AgentModelChatRequest request) {
        /*
         * 同步 chat() 只是“同步消费形态”，不再维护独立同步内核。
         * 统一复用 streamChat() 的事件流，再由状态机聚合出最终结果，避免两套实现分叉。
         */
        AssistantMessageAccumulator assistant = new AssistantMessageAccumulator();
        ToolCallAccumulator toolCalls = new ToolCallAccumulator();
        ToolLoopStreamStateMachine machine = new ToolLoopStreamStateMachine(assistant, toolCalls);

        AggregationSink sink = new AggregationSink(machine);
        streamChat(request, sink);
        if (sink.error != null) {
            throw new IllegalStateException("模型流式聚合失败", sink.error);
        }

        List<AgentToolCallRequest> completedToolCalls = toolCalls.completedCalls().stream()
                .map(call -> new AgentToolCallRequest(call.toolCallId(), call.toolName(), call.argumentsJson()))
                .toList();
        return new AgentModelChatResponse(assistant.text(), completedToolCalls, sink.promptTokens, sink.completionTokens);
    }

    @Override
    public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
        List<Message> instructions = new ArrayList<>();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            instructions.add(new SystemMessage(request.systemPrompt()));
        }
        for (AgentMessage message : request.messages()) {
            instructions.add(toSpringMessage(message));
        }
        ToolCallback[] callbacks = request.tools().stream().map(DescriptorToolCallback::new).toArray(ToolCallback[]::new);
        Prompt prompt = new Prompt(instructions, ToolCallingChatOptions.builder()
                .toolCallbacks(callbacks)
                .internalToolExecutionEnabled(false)
                .build());

        long[] sequence = new long[]{1L};
        Map<String, ToolCallDeltaState> toolStates = new LinkedHashMap<>();

        Flux<ChatResponse> flux = this.chatModel.stream(prompt);
        try {
            flux.doOnNext(response -> emitChatResponseDelta(response, sink, sequence, toolStates))
                    .doOnError(sink::onError)
                    .doOnComplete(() -> {
                        emitToolCallCompletionsIfAny(sink, sequence, toolStates);
                        sink.onComplete();
                    })
                    .blockLast();
        } catch (Throwable throwable) {
            sink.onError(throwable);
        }
    }

    @Override
    public float[] embed(String text) {
        if (this.embeddingModel == null) {
            throw new IllegalStateException("当前 ModelGateway 未配置 EmbeddingModel");
        }
        return this.embeddingModel.embed(text);
    }

    private Message toSpringMessage(AgentMessage message) {
        if (message.role() == AgentMessageRole.USER) {
            return new UserMessage(message.content());
        }
        if (message.role() == AgentMessageRole.SYSTEM) {
            return new SystemMessage(message.content());
        }
        if (message.role() == AgentMessageRole.TOOL) {
            String toolCallId = stringMetadata(message.metadata(), AgentMessageMetadataKeys.TOOL_CALL_ID);
            String toolName = stringMetadata(message.metadata(), AgentMessageMetadataKeys.TOOL_NAME);
            return ToolResponseMessage.builder()
                    .responses(List.of(new ToolResponseMessage.ToolResponse(toolCallId, toolName, message.content())))
                    .metadata(message.metadata())
                    .build();
        }
        List<AgentToolCallRequest> toolCalls = this.jsonOperations.convert(
                message.metadata().get(AgentMessageMetadataKeys.TOOL_CALLS),
                new TypeReference<List<AgentToolCallRequest>>() {
                });
        if (toolCalls != null && !toolCalls.isEmpty()) {
            List<AssistantMessage.ToolCall> springToolCalls = toolCalls.stream()
                    .map(toolCall -> new AssistantMessage.ToolCall(toolCall.id(), "function", toolCall.toolName(),
                            toolCall.argumentsJson()))
                    .toList();
            return AssistantMessage.builder()
                    .content(message.content())
                    .properties(message.metadata())
                    .toolCalls(springToolCalls)
                    .build();
        }
        return new AssistantMessage(message.content());
    }

    private String stringMetadata(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private void emitChatResponseDelta(ChatResponse response,
                                       ModelStreamSink sink,
                                       long[] sequence,
                                       Map<String, ToolCallDeltaState> toolStates) {
        if (response == null || response.getResult() == null) {
            return;
        }

        if (response.getMetadata() != null && response.getMetadata().getUsage() != null) {
            Integer promptTokens = response.getMetadata().getUsage().getPromptTokens();
            Integer completionTokens = response.getMetadata().getUsage().getCompletionTokens();
            if (promptTokens != null || completionTokens != null) {
                Map<String, Object> usagePayload = new LinkedHashMap<>();
                if (promptTokens != null) {
                    usagePayload.put("promptTokens", promptTokens);
                }
                if (completionTokens != null) {
                    usagePayload.put("completionTokens", completionTokens);
                }
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.USAGE_UPDATED,
                        ModelStreamPayloadType.USAGE,
                        usagePayload,
                        sequence[0]++));
            }
        }

        AssistantMessage output = response.getResult().getOutput();
        if (output == null) {
            return;
        }

        String text = output.getText();
        if (text != null && !text.isEmpty()) {
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", text),
                    sequence[0]++));
        }

        if (!output.hasToolCalls()) {
            return;
        }
        for (AssistantMessage.ToolCall toolCall : output.getToolCalls()) {
            if (toolCall == null) {
                continue;
            }
            String toolCallId = toolCall.id();
            if (toolCallId == null || toolCallId.isBlank()) {
                continue;
            }

            ToolCallDeltaState state = toolStates.computeIfAbsent(toolCallId, ToolCallDeltaState::new);
            if (!state.started) {
                state.started = true;
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_STARTED,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", state.toolCallId),
                        sequence[0]++));
            }

            String toolName = toolCall.name();
            if (toolName != null && !toolName.isBlank() && !toolName.equals(state.lastToolName)) {
                state.lastToolName = toolName;
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", state.toolCallId, "toolName", toolName),
                        sequence[0]++));
            }

            String arguments = toolCall.arguments();
            if (arguments != null && !arguments.isEmpty()) {
                /*
                 * 不同 Spring AI Provider 对工具调用参数的 stream chunk 语义并不完全一致：
                 * 有的返回“累加后的完整 JSON”，有的返回“增量片段”。这里做一个安全的折中：
                 * - 如果新值是旧值的前缀扩展，只发新增后缀，避免重复拼接
                 * - 否则直接把当前片段向下游透传，让状态机按顺序拼接
                 */
                String fragment = arguments;
                if (state.lastArguments != null && arguments.startsWith(state.lastArguments)) {
                    fragment = arguments.substring(state.lastArguments.length());
                }
                state.lastArguments = arguments;
                if (!fragment.isEmpty()) {
                    sink.onEvent(new ModelStreamEvent(
                            ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                            ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                            Map.of("toolCallId", state.toolCallId, "fragment", fragment),
                            sequence[0]++));
                }
            }
        }
    }

    private void emitToolCallCompletionsIfAny(ModelStreamSink sink,
                                              long[] sequence,
                                              Map<String, ToolCallDeltaState> toolStates) {
        if (toolStates.isEmpty()) {
            return;
        }
        for (ToolCallDeltaState state : toolStates.values()) {
            if (state.started) {
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_COMPLETED,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", state.toolCallId),
                        sequence[0]++));
            }
        }
    }

    /**
     * 在同步聚合场景下把流事件交给状态机累加，并记录异常与 usage 信息。
     */
    private static class AggregationSink implements ModelStreamSink {

        private final ToolLoopStreamStateMachine machine;

        private Throwable error;

        private Integer promptTokens;

        private Integer completionTokens;

        private AggregationSink(ToolLoopStreamStateMachine machine) {
            this.machine = machine;
        }

        @Override
        public void onEvent(ModelStreamEvent event) {
            if (event != null && event.eventType() == ModelStreamEventType.USAGE_UPDATED && event.payload() instanceof Map<?, ?> map) {
                Object promptTokens = map.get("promptTokens");
                Object completionTokens = map.get("completionTokens");
                if (promptTokens != null) {
                    this.promptTokens = Integer.valueOf(String.valueOf(promptTokens));
                }
                if (completionTokens != null) {
                    this.completionTokens = Integer.valueOf(String.valueOf(completionTokens));
                }
            }
            this.machine.onModelEvent(event);
        }

        @Override
        public void onComplete() {
        }

        @Override
        public void onError(Throwable throwable) {
            this.error = throwable;
        }
    }

    private static class ToolCallDeltaState {

        private final String toolCallId;
        private boolean started;
        private String lastToolName;
        private String lastArguments;

        private ToolCallDeltaState(String toolCallId) {
            this.toolCallId = toolCallId;
        }
    }

}
