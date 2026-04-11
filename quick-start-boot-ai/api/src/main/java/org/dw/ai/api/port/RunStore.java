package org.dw.ai.api.port;

import java.util.List;
import java.util.Optional;

import org.dw.ai.api.model.AgentInterrupt;
import org.dw.ai.api.model.AgentNodeExecutionRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentToolExecutionRecord;

/**
 * 运行态持久化端口。
 */
public interface RunStore {

    /**
     * 创建一条运行记录。
     *
     * @param runRecord 运行记录
     */
    void createRun(AgentRunRecord runRecord);

    /**
     * 更新运行记录。
     *
     * @param runRecord 运行记录
     */
    void updateRun(AgentRunRecord runRecord);

    /**
     * 保存节点执行记录。
     *
     * @param record 节点执行记录
     */
    void saveNodeExecution(AgentNodeExecutionRecord record);

    /**
     * 保存工具执行记录。
     *
     * @param record 工具执行记录
     */
    void saveToolExecution(AgentToolExecutionRecord record);

    /**
     * 保存中断记录。
     *
     * @param interrupt 中断记录
     */
    void saveInterrupt(AgentInterrupt interrupt);

    /**
     * 查询运行记录。
     *
     * @param runId 运行 id
     * @return 运行记录
     */
    Optional<AgentRunRecord> findRun(String runId);

    /**
     * 保存 run 树关系记录。
     *
     * @param relationRecord run 关系记录
     */
    void saveRunRelation(AgentRunRelationRecord relationRecord);

    /**
     * 按 runId 查询 run 关系记录。
     *
     * @param runId child run id
     * @return run 关系记录
     */
    Optional<AgentRunRelationRecord> findRunRelation(String runId);

    /**
     * 查询指定父 run 的直接子 run 关系集合。
     *
     * @param parentRunId 父 run id
     * @return 子 run 关系集合
     */
    List<AgentRunRelationRecord> findChildRunRelations(String parentRunId);

}
