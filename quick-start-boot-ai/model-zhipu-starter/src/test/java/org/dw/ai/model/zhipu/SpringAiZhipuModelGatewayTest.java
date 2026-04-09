package org.dw.ai.model.zhipu;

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
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.messages.AssistantMessage;
import reactor.core.publisher.Flux;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringAiZhipuModelGatewayTest {

    @Test
    void shouldStreamTextDeltaAndAllowChatToAggregateIntoFinalText() {
        ZhiPuAiChatModel chatModel = Mockito.mock(ZhiPuAiChatModel.class);
        JsonOperations jsonOperations = Mockito.mock(JsonOperations.class);
        SpringAiZhipuModelGateway gateway = new SpringAiZhipuModelGateway(chatModel, null, jsonOperations);

        assertThat(gateway).isInstanceOf(StreamingModelGateway.class);

        ChatResponse chunk1 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk1.getResult().getOutput().getText()).thenReturn("he");
        when(chunk1.getResult().getOutput().hasToolCalls()).thenReturn(false);

        ChatResponse chunk2 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk2.getResult().getOutput().getText()).thenReturn("llo");
        when(chunk2.getResult().getOutput().hasToolCalls()).thenReturn(false);

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk1, chunk2));
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("不应走同步 call"));

        AgentModelChatRequest request = new AgentModelChatRequest(
                null,
                List.of(new AgentMessage(AgentMessageRole.USER, "say hello")),
                List.of(),
                Map.of());

        CollectingSink sink = new CollectingSink();
        ((StreamingModelGateway) gateway).streamChat(request, sink);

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
        assertThat(response).isNotNull();
        assertThat(response.text()).isEqualTo("hello");
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void shouldStreamToolCallEventsAndAllowChatToAggregateToolCall() {
        ZhiPuAiChatModel chatModel = Mockito.mock(ZhiPuAiChatModel.class);
        JsonOperations jsonOperations = Mockito.mock(JsonOperations.class);
        SpringAiZhipuModelGateway gateway = new SpringAiZhipuModelGateway(chatModel, null, jsonOperations);

        AssistantMessage.ToolCall chunkToolCall1 = new AssistantMessage.ToolCall(
                "tc-1",
                "function",
                "get_weather",
                "{\"city\":\"sha");
        AssistantMessage.ToolCall chunkToolCall2 = new AssistantMessage.ToolCall(
                "tc-1",
                "function",
                "get_weather",
                "{\"city\":\"shanghai\"}");

        ChatResponse chunk1 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk1.getResult().getOutput().getText()).thenReturn("");
        when(chunk1.getResult().getOutput().hasToolCalls()).thenReturn(true);
        when(chunk1.getResult().getOutput().getToolCalls()).thenReturn(List.of(chunkToolCall1));

        ChatResponse chunk2 = Mockito.mock(ChatResponse.class, RETURNS_DEEP_STUBS);
        when(chunk2.getResult().getOutput().getText()).thenReturn("");
        when(chunk2.getResult().getOutput().hasToolCalls()).thenReturn(true);
        when(chunk2.getResult().getOutput().getToolCalls()).thenReturn(List.of(chunkToolCall2));

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk1, chunk2));
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("不应走同步 call"));

        AgentModelChatRequest request = new AgentModelChatRequest(
                null,
                List.of(new AgentMessage(AgentMessageRole.USER, "weather")),
                List.of(),
                Map.of());

        CollectingSink sink = new CollectingSink();
        ((StreamingModelGateway) gateway).streamChat(request, sink);

        assertThat(sink.error).isNull();
        assertThat(sink.completed).isTrue();
        assertThat(sink.events.stream()
                .filter(event -> event.eventType() != ModelStreamEventType.USAGE_UPDATED)
                .map(ModelStreamEvent::eventType)
                .toList()).containsExactly(
                        ModelStreamEventType.TOOL_CALL_STARTED,
                        ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                        ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                        ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                        ModelStreamEventType.TOOL_CALL_COMPLETED);
        ModelStreamEvent startedEvent = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TOOL_CALL_STARTED)
                .findFirst()
                .orElseThrow();
        ModelStreamEvent nameEvent = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TOOL_CALL_NAME_DELTA)
                .findFirst()
                .orElseThrow();
        ModelStreamEvent completedEvent = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TOOL_CALL_COMPLETED)
                .findFirst()
                .orElseThrow();
        assertThat(((Map<?, ?>) startedEvent.payload()).get("toolCallId")).isEqualTo("tc-1");
        assertThat(((Map<?, ?>) nameEvent.payload()).get("toolCallId")).isEqualTo("tc-1");
        assertThat(((Map<?, ?>) nameEvent.payload()).get("toolName")).isEqualTo("get_weather");
        assertThat(((Map<?, ?>) completedEvent.payload()).get("toolCallId")).isEqualTo("tc-1");
        List<String> fragments = sink.events.stream()
                .filter(event -> event.eventType() == ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA)
                .map(event -> String.valueOf(((Map<?, ?>) event.payload()).get("fragment")))
                .toList();
        assertThat(fragments).containsExactly("{\"city\":\"sha", "nghai\"}");

        AgentModelChatResponse response = gateway.chat(request);
        assertThat(response.toolCalls()).hasSize(1);
        AgentToolCallRequest toolCall = response.toolCalls().get(0);
        assertThat(toolCall.id()).isEqualTo("tc-1");
        assertThat(toolCall.toolName()).isEqualTo("get_weather");
        assertThat(toolCall.argumentsJson()).isEqualTo("{\"city\":\"shanghai\"}");
        verify(chatModel, never()).call(any(Prompt.class));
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
