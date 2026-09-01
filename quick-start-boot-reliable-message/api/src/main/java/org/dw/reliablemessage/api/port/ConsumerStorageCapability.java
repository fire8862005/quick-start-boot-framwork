package org.dw.reliablemessage.api.port;

/**
 * 消费存储 Adapter 对外提供的能力。
 */
public enum ConsumerStorageCapability {

    CLAIM,

    IDEMPOTENCY,

    RETRY,

    PARKED,

    BLOCK,

    COMMIT,

    OFFSET,

    WORK,

    RETRY_HANDOFF

}
