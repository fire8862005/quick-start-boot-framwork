package org.dw.ai.api.port;

import org.dw.ai.api.model.ApprovalRequest;

/**
 * 审批通知发送器。
 */
@FunctionalInterface
public interface ApprovalNotificationSender {

    /**
     * 发送审批通知。
     *
     * @param request 审批请求
     */
    void send(ApprovalRequest request);

}
