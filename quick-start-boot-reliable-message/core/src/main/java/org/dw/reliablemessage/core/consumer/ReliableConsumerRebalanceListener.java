package org.dw.reliablemessage.core.consumer;

import java.util.Collection;
import java.util.Optional;

import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.TransportConsumerPosition;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.core.transport.TransportSeekableConsumer;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;

/**
 * 消费分区再均衡监听器。
 */
final class ReliableConsumerRebalanceListener implements TransportConsumerRebalanceListener {

    private final ConsumerOffsetStore consumerOffsetStore;

    private final ConsumerCommitLedger consumerCommitLedger;

    private final ReliableMessageRecordFactory recordFactory;

    ReliableConsumerRebalanceListener(ConsumerOffsetStore consumerOffsetStore,
            ConsumerCommitLedger consumerCommitLedger, ReliableMessageRecordFactory recordFactory) {
        this.consumerOffsetStore = consumerOffsetStore;
        this.consumerCommitLedger = consumerCommitLedger;
        this.recordFactory = recordFactory;
    }

    @Override
    public void onPartitionsAssigned(TransportSeekableConsumer consumer, Collection<TransportTopicPartition> partitions,
            String groupId) {
        for (TransportTopicPartition partition : partitions) {
            Optional<ConsumerOffsetRecord> storedOffset = consumerOffsetStore.findOffset(partition.topic(),
                    partition.partition(), groupId);
            Optional<ConsumerCommitRecord> latestAckedCommit = consumerCommitLedger
                .findLatestAckedConsumerCommit(partition.topic(), partition.partition(), groupId);
            resolveRecoveryPosition(storedOffset, latestAckedCommit)
                .ifPresent(position -> consumer.seek(partition, position));
        }
    }

    private Optional<TransportConsumerPosition> resolveRecoveryPosition(Optional<ConsumerOffsetRecord> storedOffset,
            Optional<ConsumerCommitRecord> latestAckedCommit) {
        TransportConsumerPosition offsetPosition = storedOffset
            .map(offsetRecord -> new TransportConsumerPosition(offsetRecord.offset(), offsetRecord.cursor()))
            .orElse(null);
        TransportConsumerPosition ledgerPosition = latestAckedCommit
            .map(commitRecord -> new TransportConsumerPosition(commitRecord.offset(), commitRecord.cursor()))
            .orElse(null);
        if (offsetPosition == null) {
            return Optional.ofNullable(ledgerPosition);
        }
        if (ledgerPosition == null) {
            return Optional.of(offsetPosition);
        }
        if (ledgerPosition.offset() != null
                && (offsetPosition.offset() == null || ledgerPosition.offset() > offsetPosition.offset())) {
            return Optional.of(ledgerPosition);
        }
        return Optional.of(offsetPosition);
    }

    @Override
    public void onPartitionsRevokedAfterCommit(TransportSeekableConsumer consumer,
            Collection<TransportTopicPartition> partitions, String groupId) {
        for (TransportTopicPartition partition : partitions) {
            TransportConsumerPosition position = consumer.position(partition);
            ConsumerOffsetRecord offsetRecord = recordFactory.buildConsumerOffsetRecord(partition.topic(),
                    partition.partition(), groupId, position == null ? null : position.offset(),
                    position == null ? null : position.cursor());
            consumerOffsetStore.saveOffset(offsetRecord);
        }
    }

}
