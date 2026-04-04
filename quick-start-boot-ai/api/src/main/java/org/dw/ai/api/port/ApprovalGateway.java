package org.dw.ai.api.port;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ResumeCommand;

/**
 * 审批交互端口。
 */
public interface ApprovalGateway {

    /**
     * 提交一条待审批请求。
     *
     * @param request 审批请求
     */
    void submit(ApprovalRequest request);

    /**
     * 构造审批恢复命令。
     *
     * @param runId 运行 id
     * @param decision 审批命令
     * @return 恢复命令
     */
    ResumeCommand toResumeCommand(String runId, ResumeCommand decision);

}
