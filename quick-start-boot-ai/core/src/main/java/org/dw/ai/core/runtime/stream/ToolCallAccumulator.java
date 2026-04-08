package org.dw.ai.core.runtime.stream;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    private final Map<String, ToolCallBuilder> inFlightCalls = new LinkedHashMap<>();

    /**
     * 开始新的工具调用上下文，若已存在相同 ID 则重用。
     */
    public void start(String toolCallId) {
        if (toolCallId == null || toolCallId.isBlank()) {
            return;
        }
        this.inFlightCalls.computeIfAbsent(toolCallId, ToolCallBuilder::new);
    }

    /**
     * 更新工具名称，对于同一个工具 ID 可多次覆盖。
     */
    public void updateToolName(String toolCallId, String toolName) {
        ToolCallBuilder builder = this.inFlightCalls.get(toolCallId);
        if (builder != null && toolName != null) {
            builder.setToolName(toolName);
        }
    }

    /**
     * 追加 JSON 参数片段，按照收到顺序拼接。
     */
    public void appendArgumentsFragment(String toolCallId, String fragment) {
        ToolCallBuilder builder = this.inFlightCalls.get(toolCallId);
        if (builder != null && fragment != null) {
            builder.appendArgument(fragment);
        }
    }

    /**
     * 在工具调用完成时提交当前上下文并清理状态。
     */
    public void complete(String toolCallId) {
        ToolCallBuilder builder = this.inFlightCalls.remove(toolCallId);
        if (builder != null) {
            this.completedCalls.add(builder.build());
        }
    }

    /**
     * 返回已完成的工具调用列表，按照到达顺序排序。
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
