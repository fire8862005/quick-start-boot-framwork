package org.dw.ai.approval.dingtalk;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.dingtalk.config.QuickAiDingtalkApprovalNotifierProperties;
import org.dw.ai.approval.dingtalk.model.DingtalkApprovalMessagePayload;

/**
 * 钉钉审批消息构造器。
 */
public class DingtalkApprovalMessageFactory {

    public DingtalkApprovalMessagePayload create(ApprovalRequest request, QuickAiDingtalkApprovalNotifierProperties properties) {
        String detailUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId());
        String approveUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId() + "/approve");
        String rejectUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId() + "/reject");
        DingtalkApprovalMessagePayload.AtBody atBody = new DingtalkApprovalMessagePayload.AtBody(
                properties.getAtMobiles(), properties.getAtUserIds(), properties.isAtAll());
        if ("text".equalsIgnoreCase(properties.getMsgType())) {
            return new DingtalkApprovalMessagePayload(
                    "text",
                    new DingtalkApprovalMessagePayload.TextBody(
                            """
                                    收到审批请求
                                    标题：%s
                                    内容：%s
                                    runId：%s
                                    详情：%s
                                    通过：%s
                                    拒绝：%s
                                    """.formatted(request.title(), request.message(), request.runId(), detailUrl, approveUrl, rejectUrl)),
                    null,
                    atBody);
        }
        return new DingtalkApprovalMessagePayload(
                "markdown",
                null,
                new DingtalkApprovalMessagePayload.MarkdownBody(
                        "收到审批请求",
                        """
                                ## 收到审批请求
                                > 标题：%s
                                > 内容：%s
                                > runId：%s

                                [查看详情](%s)

                                [审批通过](%s)

                                [审批拒绝](%s)
                                """.formatted(request.title(), request.message(), request.runId(), detailUrl, approveUrl, rejectUrl)),
                atBody);
    }

    private String buildActionUrl(QuickAiDingtalkApprovalNotifierProperties properties, String defaultPath) {
        String baseUrl = properties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return defaultPath;
        }
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalized + defaultPath;
    }

}
