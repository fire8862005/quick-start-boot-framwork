package org.dw.reliablemessage.api.store.model;

/**
 * 消费侧持久化阻断状态。
 */
public enum ConsumerBlockState {

    /**
     * 阻断仍然生效，同一 listener/group/topic/partition 后续消息不能继续提交。
     */
    ACTIVE,

    /**
     * 应用侧重试已经耗尽，阻断保留给人工介入或后续显式处理。
     */
    RETRY_EXHAUSTED;

    /**
     * 是否仍然会阻断同一 listener/group/topic/partition 的后续消费推进。
     */
    public boolean isBlocking() {
        return this == ACTIVE || this == RETRY_EXHAUSTED;
    }

    public static ConsumerBlockState from(String value) {
        if (value == null || value.isBlank()) {
            return ACTIVE;
        }
        return ConsumerBlockState.valueOf(value.trim().toUpperCase());
    }

}
