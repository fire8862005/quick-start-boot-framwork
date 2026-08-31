package org.dw.reliablemessage.core.consumer.commit;

/**
 * 分区提交账本中的记录登记令牌。
 */
public record RecordCommitToken(PartitionCommitKey partitionKey, TransportRecordPosition position, long sequence) {
}
