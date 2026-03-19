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

    void deleteProcessingRecord(String digest);

    void saveArchivedRecord(ArchivedMessageRecord record);

    void saveDeadRecord(DeadMessageRecord record);

    List<ProcessingMessageRecord> findCompensationCandidates(int limit);
}
