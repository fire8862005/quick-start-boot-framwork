package org.dw.reliablemessage.api.listener;

/**
 * 消费失败后对同分区业务派发与连续区间 ack 的处理策略。
 */
public enum ConsumerFailurePolicy {

    /**
     * 保持当前严格阻断语义，不做框架应用侧重试。
     * <p>
     * 同一分区前面存在未解决失败记录时，后续消息不再进入 listener，也不再推进连续区间 ack。
     */
    BLOCK,

    /**
     * 将失败消息写入停车场后，允许后续消息继续推进连续区间 ack。
     * <p>
     * 该策略会削弱同分区严格顺序，只适用于允许失败消息旁路的订阅。
     */
    PARK_AND_ADVANCE,

    /**
     * 业务处理失败后先由框架按订阅配置做应用侧延迟重试。
     * <p>
     * 重试等待和耗尽后都保持同分区执行与提交阻断；重试成功后仅解除框架 block，provider 侧是否立即重投或提交由具体 MQ 能力决定。
     */
    RETRY_THEN_BLOCK,

    /**
     * 业务处理失败后先由框架按订阅配置做应用侧延迟重试。
     * <p>
     * 重试等待期间保持同分区阻断；耗尽后把失败消息隔离到停车场，解除框架 block 并允许后续消息继续派发与提交。
     */
    RETRY_THEN_PARK

}
