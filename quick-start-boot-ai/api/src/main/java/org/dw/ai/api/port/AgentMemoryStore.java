package org.dw.ai.api.port;

import java.util.List;

import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentMemoryRecord;

/**
 * 长期记忆存储端口。
 */
public interface AgentMemoryStore {

    /**
     * 检索相关长期记忆。
     *
     * @param query 查询条件
     * @return 命中记忆
     */
    List<AgentMemoryRecord> search(AgentMemoryQuery query);

    /**
     * 写入长期记忆。
     *
     * @param records 记忆记录
     */
    void save(List<AgentMemoryRecord> records);

}
