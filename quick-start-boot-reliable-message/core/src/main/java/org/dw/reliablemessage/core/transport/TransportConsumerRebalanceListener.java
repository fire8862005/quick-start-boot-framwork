package org.dw.reliablemessage.core.transport;

import java.util.Collection;

/**
 * 传输层再均衡监听器。
 */
public interface TransportConsumerRebalanceListener {

    /**
     * 分区分配完成后回调。
     *
     * @param consumer   传输层 seek/position 控制器
     * @param partitions 分配到的分区
     * @param groupId    当前消费组
     */
    void onPartitionsAssigned(TransportSeekableConsumer consumer,
                              Collection<TransportTopicPartition> partitions,
                              String groupId);

    /**
     * 分区提交并撤销后回调。
     *
     * @param consumer   传输层 seek/position 控制器
     * @param partitions 撤销的分区
     * @param groupId    当前消费组
     */
    void onPartitionsRevokedAfterCommit(TransportSeekableConsumer consumer,
                                        Collection<TransportTopicPartition> partitions,
                                        String groupId);
}
