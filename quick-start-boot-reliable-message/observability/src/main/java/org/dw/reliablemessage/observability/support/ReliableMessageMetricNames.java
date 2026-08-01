package org.dw.reliablemessage.observability.support;

/**
 * reliable-message 领域指标名称。
 */
public final class ReliableMessageMetricNames {

    public static final String SEND_TOTAL = "quick.reliable.message.send.total";

    public static final String SEND_DURATION = "quick.reliable.message.send.duration";

    public static final String SEND_FAIL_TOTAL = "quick.reliable.message.send.fail.total";

    public static final String CONSUME_TOTAL = "quick.reliable.message.consume.total";

    public static final String CONSUME_DURATION = "quick.reliable.message.consume.duration";

    public static final String DECODE_FAIL_TOTAL = "quick.reliable.message.decode.fail.total";

    public static final String HANDLE_FAIL_TOTAL = "quick.reliable.message.handle.fail.total";

    public static final String DUPLICATE_TOTAL = "quick.reliable.message.duplicate.total";

    public static final String PARKED_TOTAL = "quick.reliable.message.consume.parked.total";

    public static final String PARKED_DUPLICATE_TOTAL = "quick.reliable.message.consume.parked.duplicate.total";

    public static final String PARKED_REPLAY_TOTAL = "quick.reliable.message.consume.parked.replay.total";

    public static final String PARKED_REPLAY_FAIL_TOTAL = "quick.reliable.message.consume.parked.replay.fail.total";

    public static final String COMPENSATION_SCAN_TOTAL = "quick.reliable.message.compensation.scan.total";

    public static final String COMPENSATION_RETRY_TOTAL = "quick.reliable.message.compensation.retry.total";

    public static final String DEAD_TOTAL = "quick.reliable.message.dead.total";

    public static final String LISTENER_COUNT = "quick.reliable.message.listener.count";

    public static final String INFLIGHT_COUNT = "quick.reliable.message.inflight.count";

    public static final String BUSINESS_QUEUE_SIZE = "quick.reliable.message.business.queue.size";

    public static final String BUSINESS_ACTIVE_COUNT = "quick.reliable.message.business.active.count";

    public static final String BUSINESS_POOL_SIZE = "quick.reliable.message.business.pool.size";

    public static final String BUSINESS_REJECTED_TOTAL = "quick.reliable.message.business.rejected.total";

    public static final String BLOCKED_LISTENER_COUNT = "quick.reliable.message.consumer.blocked.listener.count";

    public static final String BLOCKED_PARTITION_COUNT = "quick.reliable.message.consumer.blocked.partition.count";

    public static final String PRODUCER_PROCESSING_BACKLOG = "quick.reliable.message.producer.processing.backlog";

    public static final String COMPENSATION_BACKLOG = "quick.reliable.message.compensation.backlog";

    public static final String PRODUCER_RUNNING = "quick.reliable.message.producer.running";

    public static final String CONSUMER_RUNNING = "quick.reliable.message.consumer.running";

    public static final String COMPENSATION_RUNNING = "quick.reliable.message.compensation.running";

    private ReliableMessageMetricNames() {
    }

}
