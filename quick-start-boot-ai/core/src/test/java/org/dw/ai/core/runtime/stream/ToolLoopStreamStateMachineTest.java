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
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_NAME_DELTA, ModelStreamPayloadType.TOOL_CALL_DELTA, Map.of("toolName", "weather"), 4));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA, Map.of("fragment", "{\"city\":\"sha"), 5));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA, ModelStreamPayloadType.STRUCTURED_JSON_DELTA, Map.of("fragment", "nghai\"}"), 6));
        machine.onModelEvent(new ModelStreamEvent(ModelStreamEventType.TOOL_CALL_COMPLETED, ModelStreamPayloadType.TOOL_CALL_DELTA, Map.of(), 7));

        assertThat(assistant.text()).isEqualTo("hello");
        assertThat(tools.completedCalls()).singleElement()
                .extracting("toolName", "argumentsJson")
                .containsExactly("weather", "{\"city\":\"shanghai\"}");
    }
}
