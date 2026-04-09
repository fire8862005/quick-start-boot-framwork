package org.dw.ai.model.openai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.port.ModelStreamSink;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Flux;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.when;

class SpringAiOpenAiModelGatewayTest {

    @Test
    void shouldStreamTextDeltaAndAllowChatToAggregateIntoFinalText() throws Exception {
        OpenAiChatModel chatModel = Mockito.mock(OpenAiChatModel.class);
        JsonOperations jsonOperations = Mockito.mock(JsonOperations.class);
        SpringAiOpenAiModelGateway gateway = new SpringAiOpenAiModelGateway(chatModel, null, jsonOperations);

        ChatResponse chunk1 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk1.getResult().getOutput().getText()).thenReturn("he");
        when(chunk1.getResult().getOutput().hasToolCalls()).thenReturn(false);

        ChatResponse chunk2 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk2.getResult().getOutput().getText()).thenReturn("llo");
        when(chunk2.getResult().getOutput().hasToolCalls()).thenReturn(false);

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk1, chunk2));

        AgentModelChatRequest request = new AgentModelChatRequest(
                null,
                List.of(new AgentMessage(AgentMessageRole.USER, "say hello")),
                List.of(),
                Map.of());

        CollectingSink sink = new CollectingSink();
        gateway.streamChat(request, sink);

        assertThat(sink.error).isNull();
        assertThat(sink.completed).isTrue();
        assertThat(sink.events)
                .extracting(ModelStreamEvent::eventType)
                .contains(ModelStreamEventType.TEXT_DELTA);
        List<String> textDeltas = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TEXT_DELTA)
                .map(event -> String.valueOf(((Map<?, ?>) event.payload()).get("text")))
                .toList();
        assertThat(textDeltas).containsExactly("he", "llo");

        AgentModelChatResponse response = gateway.chat(request);
        assertThat(response.text()).isEqualTo("hello");
    }

    @Test
    void shouldStreamToolCallArgumentsFragmentsAndAllowChatToAggregateThem() {
        OpenAiChatModel chatModel = Mockito.mock(OpenAiChatModel.class);
        JsonOperations jsonOperations = Mockito.mock(JsonOperations.class);
        SpringAiOpenAiModelGateway gateway = new SpringAiOpenAiModelGateway(chatModel, null, jsonOperations);

        AssistantMessage.ToolCall chunkToolCall1 = new AssistantMessage.ToolCall(
                "tc-1",
                "function",
                "get_weather",
                "{\"city\":\"sha");
        AssistantMessage.ToolCall chunkToolCall2 = new AssistantMessage.ToolCall(
                "tc-1",
                "function",
                "get_weather",
                "nghai\"}");

        ChatResponse chunk1 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk1.getResult().getOutput().getText()).thenReturn("");
        when(chunk1.getResult().getOutput().hasToolCalls()).thenReturn(true);
        when(chunk1.getResult().getOutput().getToolCalls()).thenReturn(List.of(chunkToolCall1));

        ChatResponse chunk2 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk2.getResult().getOutput().getText()).thenReturn("");
        when(chunk2.getResult().getOutput().hasToolCalls()).thenReturn(true);
        when(chunk2.getResult().getOutput().getToolCalls()).thenReturn(List.of(chunkToolCall2));

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk1, chunk2));

        AgentModelChatRequest request = new AgentModelChatRequest(
                null,
                List.of(new AgentMessage(AgentMessageRole.USER, "weather")),
                List.of(),
                Map.of());

        CollectingSink sink = new CollectingSink();
        gateway.streamChat(request, sink);

        assertThat(sink.error).isNull();
        assertThat(sink.completed).isTrue();

        List<ModelStreamEvent> toolArgEvents = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA)
                .toList();
        assertThat(toolArgEvents).hasSize(2);
        List<String> fragments = toolArgEvents.stream()
                .map(event -> String.valueOf(((Map<?, ?>) event.payload()).get("fragment")))
                .toList();
        assertThat(fragments).containsExactly("{\"city\":\"sha", "nghai\"}");

        AgentModelChatResponse response = gateway.chat(request);
        assertThat(response.toolCalls()).hasSize(1);
        AgentToolCallRequest toolCall = response.toolCalls().get(0);
        assertThat(toolCall.id()).isEqualTo("tc-1");
        assertThat(toolCall.toolName()).isEqualTo("get_weather");
        assertThat(toolCall.argumentsJson()).isEqualTo("{\"city\":\"shanghai\"}");
    }

    @Test
    void shouldPublishUsageUpdatesAndAggregateUsageIntoChatResponse() {
        OpenAiChatModel chatModel = Mockito.mock(OpenAiChatModel.class);
        JsonOperations jsonOperations = Mockito.mock(JsonOperations.class);
        SpringAiOpenAiModelGateway gateway = new SpringAiOpenAiModelGateway(chatModel, null, jsonOperations);

        ChatResponse chunk = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk.getResult().getOutput().getText()).thenReturn("hello");
        when(chunk.getResult().getOutput().hasToolCalls()).thenReturn(false);
        when(chunk.getMetadata().getUsage().getPromptTokens()).thenReturn(12);
        when(chunk.getMetadata().getUsage().getCompletionTokens()).thenReturn(34);

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk));

        AgentModelChatRequest request = new AgentModelChatRequest(
                null,
                List.of(new AgentMessage(AgentMessageRole.USER, "say hello")),
                List.of(),
                Map.of());

        CollectingSink sink = new CollectingSink();
        gateway.streamChat(request, sink);

        assertThat(sink.error).isNull();
        assertThat(sink.completed).isTrue();
        ModelStreamEvent usageEvent = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.USAGE_UPDATED)
                .findFirst()
                .orElseThrow();
        assertThat(usageEvent.payload()).isEqualTo(Map.of("promptTokens", 12, "completionTokens", 34));

        AgentModelChatResponse response = gateway.chat(request);
        assertThat(response.text()).isEqualTo("hello");
        assertThat(response.promptTokens()).isEqualTo(12);
        assertThat(response.completionTokens()).isEqualTo(34);
    }

    private static class CollectingSink implements ModelStreamSink {

        private final List<ModelStreamEvent> events = new ArrayList<>();
        private boolean completed;
        private Throwable error;

        @Override
        public void onEvent(ModelStreamEvent event) {
            this.events.add(event);
        }

        @Override
        public void onComplete() {
            this.completed = true;
        }

        @Override
        public void onError(Throwable throwable) {
            this.error = throwable;
        }
    }
}
