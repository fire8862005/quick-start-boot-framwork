package org.dw.reliablemessage.core.consumer;

/**
 * 单条消费记录处理结果。
 */
public enum RecordProcessResult {

    SUCCESS(true, false, "0", "success"),
    CONFIRM_PENDING(true, false, "reliable-message.consume-confirm", "confirm_pending"),
    DUPLICATE(true, false, "reliable-message.duplicate", "duplicate"),
    PARKED(true, false, "reliable-message.parked", "parked"),
    PARKED_DUPLICATE(true, false, "reliable-message.parked", "parked_duplicate"),
    RETRY_HANDOFF(true, true, "reliable-message.retry-handoff", "retry_handoff"),
    IN_PROGRESS(false, false, "reliable-message.in_progress", "in_progress"),
    PREVIOUS_FAILURE_BLOCKED(false, false, "reliable-message.previous-failure-blocked", "previous_failure_blocked"),
    CLAIM_OWNER_LOST(false, false, "reliable-message.claim-owner-lost", "claim_owner_lost"),
    DECODE_FAIL(false, false, "reliable-message.decode", "decode_fail"),
    HANDLE_FAIL(false, false, "reliable-message.handle", "handle_fail"),
    CONSUME_FAIL(false, false, "reliable-message.consume", "consume_fail");

    private final boolean ackable;

    private final boolean barrierAfterCommit;

    private final String code;

    private final String observationResult;

    RecordProcessResult(boolean ackable, boolean barrierAfterCommit, String code, String observationResult) {
        this.ackable = ackable;
        this.barrierAfterCommit = barrierAfterCommit;
        this.code = code;
        this.observationResult = observationResult;
    }

    public boolean ackable() {
        return ackable;
    }

    public boolean barrierAfterCommit() {
        return barrierAfterCommit;
    }

    public String code() {
        return code;
    }

    public String observationResult() {
        return observationResult;
    }

    public boolean allowsFollowingDispatch() {
        return this == SUCCESS || this == CONFIRM_PENDING || this == DUPLICATE || this == PARKED
                || this == PARKED_DUPLICATE;
    }

}
