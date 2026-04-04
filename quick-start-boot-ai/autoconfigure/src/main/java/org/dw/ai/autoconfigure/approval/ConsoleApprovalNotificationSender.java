package org.dw.ai.autoconfigure.approval;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 控制台审批通知发送器。
 */
public class ConsoleApprovalNotificationSender implements ApprovalNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(ConsoleApprovalNotificationSender.class);

    private final String approveUrlTemplate;

    private final String rejectUrlTemplate;

    public ConsoleApprovalNotificationSender(String approveUrlTemplate, String rejectUrlTemplate) {
        this.approveUrlTemplate = approveUrlTemplate;
        this.rejectUrlTemplate = rejectUrlTemplate;
    }

    @Override
    public void send(ApprovalRequest request) {
        log.info("收到审批请求: runId={}, title={}, message={}", request.runId(), request.title(), request.message());
        if (this.approveUrlTemplate != null) {
            log.info("审批通过调用地址: {}", this.approveUrlTemplate.replace("{runId}", request.runId()));
        }
        if (this.rejectUrlTemplate != null) {
            log.info("审批拒绝调用地址: {}", this.rejectUrlTemplate.replace("{runId}", request.runId()));
        }
    }

}
