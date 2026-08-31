package org.dw.reliablemessage.core.consumer.commit;

/**
 * 分区位置在提交账本中的生命周期。
 */
enum PositionLifecycle {

    REGISTERED, ACKABLE_PENDING, UNRESOLVED_FAIL

}
