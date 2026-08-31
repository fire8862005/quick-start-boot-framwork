package org.dw.reliablemessage.core.consumer.commit;

/**
 * group/topic/partition 维度的提交账本 key。
 */
public record PartitionCommitKey(String groupId, String topic, int partition) {
}
