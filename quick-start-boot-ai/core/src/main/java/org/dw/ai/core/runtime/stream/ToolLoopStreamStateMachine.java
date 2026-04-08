package org.dw.ai.core.runtime.stream;

import java.util.Map;

import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;

/**
 * 状态机负责把模型事件分发到助手文本与工具调用两个累加器。
 */
public class ToolLoopStreamStateMachine {

    private final AssistantMessageAccumulator assistant;
    private final ToolCallAccumulator toolCalls;

    public ToolLoopStreamStateMachine(AssistantMessageAccumulator assistant, ToolCallAccumulator toolCalls) {
        this.assistant = assistant;
        this.toolCalls = toolCalls;
    }

    /**
     * 接收模型事件并按类型路由到对应的聚合逻辑。
     */
    public void onModelEvent(ModelStreamEvent event) {
        if (event == null || event.eventType() == null) {
            return;
        }
        ModelStreamEventType eventType = event.eventType();
        switch (eventType) {
            case TEXT_DELTA -> handleTextDelta(event);
            case TOOL_CALL_STARTED -> handleToolCallStarted(event);
            case TOOL_CALL_NAME_DELTA -> handleToolCallName(event);
            case TOOL_CALL_ARGUMENTS_DELTA -> handleToolCallArguments(event);
            case TOOL_CALL_COMPLETED -> handleToolCallCompleted();
            default -> {
            }
        }
    }

    private void handleTextDelta(ModelStreamEvent event) {
        Object payload = event.payload();
        if (payload instanceof Map<?, ?> map) {
            Object rawText = map.get("text");
            if (rawText != null) {
                this.assistant.appendText(String.valueOf(rawText));
            }
        } else if (payload != null) {
            this.assistant.appendText(payload.toString());
        }
    }

    private void handleToolCallStarted(ModelStreamEvent event) {
        Object payload = event.payload();
        if (payload instanceof Map<?, ?> map) {
            Object id = map.get("toolCallId");
            if (id instanceof String idText) {
                this.toolCalls.start(idText);
            }
        }
    }

    private void handleToolCallName(ModelStreamEvent event) {
        Object payload = event.payload();
        if (payload instanceof Map<?, ?> map) {
            Object name = map.get("toolName");
            if (name != null) {
                this.toolCalls.updateToolName(String.valueOf(name));
            }
        }
    }

    private void handleToolCallArguments(ModelStreamEvent event) {
        Object payload = event.payload();
        if (payload instanceof Map<?, ?> map) {
            Object fragment = map.get("fragment");
            if (fragment != null) {
                this.toolCalls.appendArgumentsFragment(String.valueOf(fragment));
            }
        }
    }

    private void handleToolCallCompleted() {
        this.toolCalls.complete();
    }
}
