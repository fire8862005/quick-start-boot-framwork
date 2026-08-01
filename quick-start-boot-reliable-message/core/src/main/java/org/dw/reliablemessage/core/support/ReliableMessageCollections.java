package org.dw.reliablemessage.core.support;

/**
 * Mongo 集合名称定义。
 */
public final class ReliableMessageCollections {

    public static final String PRODUCER_REQUEST_LOG = "reliable_message_request_log";

    public static final String PROCESSING_LOG = "reliable_message_processing_log";

    public static final String ARCHIVED_LOG = "reliable_message_archived_log";

    public static final String DEAD_LOG = "reliable_message_dead_log";

    public static final String CONSUMER_LOG = "reliable_message_consumer_log";

    public static final String CONSUMER_BLOCK_LOG = "reliable_message_consumer_block_log";

    public static final String CONSUMER_PARKED_LOG = "reliable_message_consumer_parked_log";

    public static final String CONSUMER_RETRY_LOG = "reliable_message_consumer_retry_log";

    public static final String CONSUMER_COMMIT_LOG = "reliable_message_consumer_commit_log";

    public static final String CONSUMER_WORK_LOG = "reliable_message_consumer_work_log";

    public static final String CONSUMER_OFFSET_LOG = "reliable_message_consumer_offset_log";

    private ReliableMessageCollections() {
    }

}
