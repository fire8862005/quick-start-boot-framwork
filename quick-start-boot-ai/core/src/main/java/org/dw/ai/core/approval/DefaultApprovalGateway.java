package org.dw.ai.core.approval;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认审批网关，把审批请求分发给通知发送器，并构造恢复命令。
 */
public class DefaultApprovalGateway implements ApprovalGateway {

    private static final Logger log = LoggerFactory.getLogger(DefaultApprovalGateway.class);

    private final List<ApprovalNotificationSender> notificationSenders;

    private final Executor notificationExecutor;

    public DefaultApprovalGateway(List<ApprovalNotificationSender> notificationSenders, Executor notificationExecutor) {
        this.notificationSenders = notificationSenders;
        this.notificationExecutor = notificationExecutor;
    }

    @Override
    public void submit(ApprovalRequest request) {
        for (ApprovalNotificationSender notificationSender : this.notificationSenders) {
            CompletableFuture.runAsync(() -> safeSend(notificationSender, request), this.notificationExecutor);
        }
    }

    @Override
    public ResumeCommand toResumeCommand(String runId, ResumeCommand decision) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (decision.payload() != null) {
            payload.putAll(decision.payload());
        }
        payload.put("runId", runId);
        return ResumeCommand.approval(decision.approvalDecision(), Map.copyOf(payload));
    }

    private void safeSend(ApprovalNotificationSender notificationSender, ApprovalRequest request) {
        try {
            notificationSender.send(request);
        }
        catch (Exception ex) {
            log.warn("审批通知发送失败，sender={}, runId={}", notificationSender.getClass().getName(), request.runId(), ex);
        }
    }

}
