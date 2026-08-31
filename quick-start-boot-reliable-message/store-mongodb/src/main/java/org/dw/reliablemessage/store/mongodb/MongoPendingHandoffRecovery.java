package org.dw.reliablemessage.store.mongodb;

/**
 * Mongo 模块内部的 pending handoff 恢复 seam。
 */
interface MongoPendingHandoffRecovery {

    void recoverPendingHandoffs(int limit);

}
