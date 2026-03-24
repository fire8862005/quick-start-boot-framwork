package org.dw.reliablemessage.api.port;

import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.DeadMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;

/**
 * 生产侧日志与状态存储端口。
 */
public interface ProducerLogStore {

    void saveRequestLog(ProducerRequestLogRecord requestLog);

    void saveProcessingRecord(ProcessingMessageRecord record);

    Optional<ProcessingMessageRecord> findProcessingRecord(String digest);

    void updateProcessingRecord(ProcessingMessageRecord record);

    /**
     * 基于当前记录快照做一次 compare-and-set 更新。
     * <p>
     * 主要用于补偿扫描场景，避免多个扫描线程基于同一份旧快照把记录重复推进到补偿发送态。
     *
     * @return true 表示当前快照仍然有效且状态切换成功
     */
    default boolean tryUpdateProcessingRecord(ProcessingMessageRecord current, ProcessingMessageRecord next) {
        updateProcessingRecord(next);
        return true;
    }

    /**
     * 发送仍在进行时刷新 dispatching 记录活动时间，避免补偿线程把活跃发送误判成僵尸记录。
     *
     * @return true 表示仍存在可刷新的 dispatching 记录
     */
    default boolean touchDispatchingRecord(String digest) {
        return findProcessingRecord(digest)
                .filter(ProcessingMessageRecord::isDispatching)
                .map(record -> {
                    updateProcessingRecord(record.touchDispatching());
                    return true;
                })
                .orElse(false);
    }

    void deleteProcessingRecord(String digest);

    void saveArchivedRecord(ArchivedMessageRecord record);

    void saveDeadRecord(DeadMessageRecord record);

    List<ProcessingMessageRecord> findCompensationCandidates(int limit);

    /**
     * 当前 processing log 中仍未归档的记录数量。
     * <p>
     * 默认返回 0，便于非 Mongo 实现按需渐进支持。
     */
    default long countProcessingBacklog() {
        return 0L;
    }

    /**
     * 当前等待补偿处理的记录数量。
     * <p>
     * 默认返回 0，便于非 Mongo 实现按需渐进支持。
     */
    default long countCompensationBacklog() {
        return 0L;
    }
}
