package org.dw.reliablemessage.core.transport;

/**
 * 传输层消费游标控制接口。
 */
public interface TransportSeekableConsumer {

    /**
     * 将分区游标移动到指定 offset。
     *
     * @param partition 分区
     * @param offset    offset
     */
    void seek(TransportTopicPartition partition, long offset);

    /**
     * 查询当前分区位置。
     *
     * @param partition 分区
     * @return 当前 offset
     */
    long position(TransportTopicPartition partition);
}
