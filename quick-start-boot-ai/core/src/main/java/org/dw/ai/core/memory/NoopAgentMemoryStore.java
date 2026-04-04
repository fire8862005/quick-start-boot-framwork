package org.dw.ai.core.memory;

import java.util.List;

import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.port.AgentMemoryStore;

/**
 * 默认空记忆实现。
 */
public class NoopAgentMemoryStore implements AgentMemoryStore {

    @Override
    public List<AgentMemoryRecord> search(AgentMemoryQuery query) {
        return List.of();
    }

    @Override
    public void save(List<AgentMemoryRecord> records) {
        // 默认忽略写入。
    }

}
