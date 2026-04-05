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
     * 使用通用属性键读取属性。
     *
     * @param key 属性键
     * @param <T> 值类型
     * @return 属性值
     */
    public <T> T getAttribute(AttributeKey<T> key) {
        return key.cast(this.attributes.get(key.name()));
    }

}
