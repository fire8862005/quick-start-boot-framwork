package org.dw.ai.api.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * 工作流共享状态。
 */
@Getter
@Setter
public class AgentState {

    private String runId;

    private String workflowId;

    private String ownerId;

    private String sessionId;

    private String inputText;

    private String outputText;

    private String errorMessage;

    private String currentNodeId;

    private String systemPrompt;

    /**
     * checkpoint 递增序号，保证跨进程恢复后仍能稳定选出最新快照。
     */
    private long checkpointSequence;

    private ApprovalRequest pendingApproval;

    private ResumeCommand resumeCommand;

    private final List<AgentMessage> messages = new ArrayList<>();

    private final List<AgentMemoryRecord> retrievedMemories = new ArrayList<>();

    private final List<AgentToolCallResult> toolResults = new ArrayList<>();

    private final Map<String, Object> attributes = new LinkedHashMap<>();

    /**
     * 设置属性。
     *
     * @param key 属性键
     * @param value 属性值
     */
    public void putAttribute(String key, Object value) {
        this.attributes.put(key, value);
    }

    /**
     * 使用通用属性键设置属性。
     *
     * @param key 属性键
     * @param value 属性值
     * @param <T> 值类型
     */
    public <T> void putAttribute(AttributeKey<T> key, T value) {
        this.attributes.put(key.name(), value);
    }

    /**
     * 读取属性。
     *
     * @param key 属性键
     * @return 属性值
     */
    public Object getAttribute(String key) {
        return this.attributes.get(key);
    }

    /**
     * 使用通用属性键读取属性。
     *
     * @param key 属性键
     * @param <T> 值类型
     * @return 属性值
     */
    public <T> T getAttribute(AttributeKey<T> key) {
        return key.cast(this.attributes.get(key.name()));
    }

    /**
     * 按类型读取属性。
     *
     * @param key 属性键
     * @param type 目标类型
     * @param <T> 泛型类型
     * @return 转换后的结果
     */
    public <T> T getAttribute(String key, Class<T> type) {
        Object value = this.attributes.get(key);
        if (value == null) {
            return null;
        }
        return type.cast(value);
    }

}
