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
}
