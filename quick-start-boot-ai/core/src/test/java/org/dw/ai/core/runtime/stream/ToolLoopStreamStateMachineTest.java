package org.dw.ai.core.runtime.stream;

import java.util.Map;

import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ToolLoopStreamStateMachineTest {

    @Test
    void shouldAggregateTextAndToolFragments() {
        AssistantMessageAccumulator assistant = new AssistantMessageAccumulator();
        ToolCallAccumulator tools = new ToolCallAccumulator();
        ToolLoopStreamStateMachine machine = new ToolLoopStreamStateMachine(assistant, tools);

        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TEXT_DELTA, ModelStreamPayloadType.TEXT_DELTA, Map.of("text", "he"), 1));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TEXT_DELTA, ModelStreamPayloadType.TEXT_DELTA, Map.of("text", "llo"), 2));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_STARTED, ModelStreamPayloadType.TOOL_CALL_DELTA, Map.of("toolCallId", "tc-1"), 3));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_NAME_DELTA, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-1", "toolName", "weather"), 4));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                Map.of("toolCallId", "tc-1", "fragment", "{\"city\":\"sha"), 5));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                Map.of("toolCallId", "tc-1", "fragment", "nghai\"}"), 6));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_COMPLETED, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-1"), 7));

        assertThat(assistant.text()).isEqualTo("hello");
        assertThat(tools.completedCalls()).singleElement()
                .extracting("toolName", "argumentsJson")
                .containsExactly("weather", "{\"city\":\"shanghai\"}");
    }

    @Test
    void shouldCollectMultipleConcreteToolCalls() {
        AssistantMessageAccumulator assistant = new AssistantMessageAccumulator();
        ToolCallAccumulator tools = new ToolCallAccumulator();
        ToolLoopStreamStateMachine machine = new ToolLoopStreamStateMachine(assistant, tools);

        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_STARTED, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-1"), 1));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_NAME_DELTA, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-1", "toolName", "weather"), 2));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                Map.of("toolCallId", "tc-1", "fragment", "{\"city\":\"shanghai\"}"), 3));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_STARTED, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-2"), 4));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_NAME_DELTA, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-2", "toolName", "calculator"), 5));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                Map.of("toolCallId", "tc-2", "fragment", "{\"expr\":\"1+1\"}"), 6));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_COMPLETED, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-1"), 7));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_COMPLETED, ModelStreamPayloadType.TOOL_CALL_DELTA,
                Map.of("toolCallId", "tc-2"), 8));

        assertThat(tools.completedCalls()).hasSize(2);
        assertThat(tools.completedCalls()).extracting("toolCallId", "toolName", "argumentsJson")
                .containsExactly(
                        org.assertj.core.api.Assertions.tuple("tc-1", "weather", "{\"city\":\"shanghai\"}"),
                        org.assertj.core.api.Assertions.tuple("tc-2", "calculator", "{\"expr\":\"1+1\"}")
                );
    }
}
