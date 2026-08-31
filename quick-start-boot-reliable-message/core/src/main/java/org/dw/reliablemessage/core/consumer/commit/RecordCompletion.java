package org.dw.reliablemessage.core.consumer.commit;

import org.dw.reliablemessage.core.consumer.RecordProcessResult;

/**
 * 批内单条记录处理完成事件。
 */
public record RecordCompletion(int index, RecordCommitToken token, RecordProcessResult result) {
}
