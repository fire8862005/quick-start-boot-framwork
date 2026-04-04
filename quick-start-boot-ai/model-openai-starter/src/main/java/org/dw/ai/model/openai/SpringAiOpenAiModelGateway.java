package org.dw.ai.model.openai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;

import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageMetadataKeys;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.port.ModelGateway;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.lang.Nullable;
import org.springframework.ai.tool.ToolCallback;
import quick.start.boot.json.api.JsonOperations;

/**
 * 基于 Spring AI 的默认模型适配器。
 */
public class SpringAiOpenAiModelGateway implements ModelGateway {

    private final ChatModel chatModel;

    @Nullable
    private final EmbeddingModel embeddingModel;

    private final JsonOperations jsonOperations;

    public SpringAiOpenAiModelGateway(ChatModel chatModel, @Nullable EmbeddingModel embeddingModel, JsonOperations jsonOperations) {
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.jsonOperations = jsonOperations;
    }

    @Override
    public AgentModelChatResponse chat(AgentModelChatRequest request) {
        List<Message> instructions = new ArrayList<>();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            instructions.add(new SystemMessage(request.systemPrompt()));
        }
        for (AgentMessage message : request.messages()) {
            instructions.add(toSpringMessage(message));
        }
        ToolCallback[] callbacks = request.tools()
                .stream()
                .map(DescriptorToolCallback::new)
                .toArray(ToolCallback[]::new);
        Prompt prompt = new Prompt(instructions, ToolCallingChatOptions.builder()
                .toolCallbacks(callbacks)
                .internalToolExecutionEnabled(false)
                .build());
        ChatResponse response = this.chatModel.call(prompt);
        AssistantMessage output = response.getResult().getOutput();
        List<AgentToolCallRequest> toolCalls = output.hasToolCalls()
                ? output.getToolCalls().stream()
                .map(toolCall -> new AgentToolCallRequest(toolCall.id(), toolCall.name(), toolCall.arguments()))
                .toList()
                : List.of();
        Integer promptTokens = response.getMetadata() == null || response.getMetadata().getUsage() == null
                ? null
                : response.getMetadata().getUsage().getPromptTokens();
        Integer completionTokens = response.getMetadata() == null || response.getMetadata().getUsage() == null
                ? null
                : response.getMetadata().getUsage().getCompletionTokens();
        return new AgentModelChatResponse(output.getText(), toolCalls, promptTokens, completionTokens);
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

}
