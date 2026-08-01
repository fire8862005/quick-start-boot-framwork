package org.dw.reliablemessage.api.store.model;

/**
 * 消费提交账本状态。
 */
public enum ConsumerCommitState {

    /**
     * 已准备提交，但尚未确认 provider ack 成功。
     */
    PENDING,

    /**
     * provider ack 已成功，框架 offset 仍需要补偿落库。
     */
    ACKED,

    /**
     * provider ack 与框架 offset 都已完成。
     */
    OFFSET_SAVED;

    public static ConsumerCommitState from(String value) {
        if (value == null || value.isBlank()) {
            return PENDING;
        }
        return ConsumerCommitState.valueOf(value.trim().toUpperCase());
    }

}
