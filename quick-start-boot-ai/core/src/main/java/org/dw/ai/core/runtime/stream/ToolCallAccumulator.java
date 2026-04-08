package org.dw.ai.core.runtime.stream;

import java.util.ArrayList;
import java.util.List;

/**
 * 聚合工具调用事件，记录已完成的调用信息。
 */
public class ToolCallAccumulator {

    /**
     * 工具调用的聚合结果，包含调用 ID、名称与参数 JSON。
     */
    public record ToolCall(String toolCallId, String toolName, String argumentsJson) {
    }

    private final List<ToolCall> completedCalls = new ArrayList<>();
    private ToolCallBuilder current;

    /**
     * 开始新的工具调用上下文，后续名称与参数片段会追加到该上下文。
     */
    public void start(String toolCallId) {
        if (toolCallId == null || toolCallId.isBlank()) {
            return;
        }
        this.current = new ToolCallBuilder(toolCallId);
    }

    /**
     * 累加工具名称更新，较晚事件会覆盖前面的值。
     */
    public void updateToolName(String toolName) {
        if (this.current != null && toolName != null && !toolName.isBlank()) {
            this.current.setToolName(toolName);
        }
    }

    /**
     * 追加 JSON 参数片段，按接收顺序拼接完整参数。
     */
    public void appendArgumentsFragment(String fragment) {
        if (this.current != null && fragment != null) {
            this.current.appendArgument(fragment);
        }
    }

    /**
     * 工具调用完成时将当前上下文提交到已完成集合，并清理状态。
     */
    public void complete() {
        if (this.current != null) {
            this.completedCalls.add(this.current.build());
            this.current = null;
        }
    }

    /**
     * 返回已完成的工具调用列表，保持不可变性。
     */
    public List<ToolCall> completedCalls() {
        return List.copyOf(this.completedCalls);
    }

    private static class ToolCallBuilder {
        private final String toolCallId;
        private String toolName;
        private final StringBuilder arguments = new StringBuilder();

        private ToolCallBuilder(String toolCallId) {
            this.toolCallId = toolCallId;
        }

        private void setToolName(String toolName) {
            this.toolName = toolName;
        }

        private void appendArgument(String fragment) {
            this.arguments.append(fragment);
        }

        private ToolCall build() {
            return new ToolCall(this.toolCallId, this.toolName, this.arguments.toString());
        }
    }
}
