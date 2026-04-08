package org.dw.ai.core.runtime.stream;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;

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
        switch (event.eventType()) {
            case TEXT_DELTA -> handleTextDelta(event);
            case TOOL_CALL_STARTED -> handleToolCallStarted(event);
            case TOOL_CALL_NAME_DELTA -> handleToolCallName(event);
            case TOOL_CALL_ARGUMENTS_DELTA -> handleToolCallArguments(event);
            case TOOL_CALL_COMPLETED -> handleToolCallCompleted(event);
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
        Map<String, Object> payload = toPayloadMap(event.payload());
        String toolCallId = getToolCallId(payload);
        if (toolCallId != null) {
            this.toolCalls.start(toolCallId);
        }
    }

    private void handleToolCallName(ModelStreamEvent event) {
        Map<String, Object> payload = toPayloadMap(event.payload());
        String toolCallId = getToolCallId(payload);
        if (toolCallId != null) {
            Object name = payload.get("toolName");
            if (name != null) {
                this.toolCalls.updateToolName(toolCallId, String.valueOf(name));
            }
        }
    }

    private void handleToolCallArguments(ModelStreamEvent event) {
        Map<String, Object> payload = toPayloadMap(event.payload());
        String toolCallId = getToolCallId(payload);
        if (toolCallId != null) {
            Object fragment = payload.get("fragment");
            if (fragment != null) {
                this.toolCalls.appendArgumentsFragment(toolCallId, String.valueOf(fragment));
            }
        }
    }

    private void handleToolCallCompleted(ModelStreamEvent event) {
        Map<String, Object> payload = toPayloadMap(event.payload());
        String toolCallId = getToolCallId(payload);
        if (toolCallId != null) {
            this.toolCalls.complete(toolCallId);
        }
    }

    private static Map<String, Object> toPayloadMap(Object payload) {
        if (payload instanceof Map<?, ?> map) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null) {
                    normalized.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return normalized;
        }
        return Map.of();
    }

    private static String getToolCallId(Map<String, Object> payload) {
        Object toolCallId = payload.get("toolCallId");
        if (toolCallId instanceof String id && !id.isBlank()) {
            return id;
        }
        if (toolCallId != null) {
            return String.valueOf(toolCallId);
        }
        return null;
    }
}
