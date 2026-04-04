package org.dw.ai.api.model;

/**
 * 全局执行选项。
 */
public record AgentExecutionOptions(
        int maxToolIterations,
        int memoryTopK) {
}
