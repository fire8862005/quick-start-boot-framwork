package org.dw.reliablemessage.api.store.model;

/**
 * 消费应用侧重试任务状态。
 */
public enum ConsumerRetryState {

    /**
     * 等待下次重试时间到达。
     */
    WAITING,

    /**
     * 已被某个实例抢占执行。
     */
    PROCESSING,

    /**
     * 重试任务已经完成，后续不再扫描。
     */
    COMPLETED,

    /**
     * 找不到对应 listener，任务被隔离等待运维处理。
     */
    ORPHANED;

    public static ConsumerRetryState from(String value) {
        if (value == null || value.isBlank()) {
            return WAITING;
        }
        return ConsumerRetryState.valueOf(value.trim().toUpperCase());
    }

}
