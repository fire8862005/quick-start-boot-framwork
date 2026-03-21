package org.dw.reliablemessage.core.transport;

/**
 * 传输层消费游标控制接口。
 */
public interface TransportSeekableConsumer {

    /**
     * 将分区游标移动到指定位置。
     *
     * @param partition 分区
     * @param position  provider-neutral 位置
     */
    void seek(TransportTopicPartition partition, TransportConsumerPosition position);

    /**
     * 查询当前分区位置。
     *
     * @param partition 分区
     * @return 当前 provider-neutral 位置
     */
    TransportConsumerPosition position(TransportTopicPartition partition);
}
