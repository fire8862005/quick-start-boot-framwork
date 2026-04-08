package org.dw.ai.core.runtime.stream;

/**
 * 在模型流中收集助手文本增量，保持最终可读文本。
 */
public class AssistantMessageAccumulator {

    private final StringBuilder builder = new StringBuilder();

    /**
     * 追加模型返回的文本碎片，按序拼接以恢复完整助手输出。
     */
    public void appendText(String fragment) {
        if (fragment == null || fragment.isEmpty()) {
            return;
        }
        this.builder.append(fragment);
    }

    /**
     * 获取当前已聚合的文本，供后续逻辑读取。
     */
    public String text() {
        return this.builder.toString();
    }

    /**
     * 清理已有内容，通常在一次工具循环结束或重试前调用。
     */
    public void reset() {
        this.builder.setLength(0);
    }
}
