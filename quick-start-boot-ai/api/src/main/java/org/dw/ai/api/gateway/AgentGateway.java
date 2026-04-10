package org.dw.ai.api.gateway;

import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.ResumeCommand;

/**
 * AI 工作流统一入口。
 */
public interface AgentGateway {

    /**
     * 发起一次工作流执行。
     *
     * @param request 执行请求
     * @return 执行结果摘要
     */
    AgentResponse start(AgentRequest request);

    /**
     * 从中断点恢复执行。
     *
     * @param runId 运行 id
     * @param command 恢复命令
     * @return 恢复后的结果摘要
     */
    AgentResponse resume(String runId, ResumeCommand command);

    /**
     * 查询一次运行态摘要。
     *
     * @param runId 运行 id
     * @return 运行态摘要
     */
    AgentRunView getRun(String runId);

    /**
     * 查询一次运行树。
     *
     * @param runId 任意节点 run id；实现需返回根 run、全部关联 run 与关系边
     * @return 运行树视图
     */
    AgentRunTreeView getRunTree(String runId);

}
