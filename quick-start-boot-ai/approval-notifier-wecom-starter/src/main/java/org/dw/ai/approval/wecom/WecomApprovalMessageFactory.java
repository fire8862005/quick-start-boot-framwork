package org.dw.ai.approval.wecom;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.wecom.config.QuickAiWecomApprovalNotifierProperties;
import org.dw.ai.approval.wecom.model.WecomApprovalMessagePayload;

/**
 * 企业微信审批消息构造器。
 */
public class WecomApprovalMessageFactory {

    public WecomApprovalMessagePayload create(ApprovalRequest request, QuickAiWecomApprovalNotifierProperties properties) {
        String approveUrl = buildActionUrl(request.runId(), properties, "/quick-ai/approvals/" + request.runId() + "/approve");
        String rejectUrl = buildActionUrl(request.runId(), properties, "/quick-ai/approvals/" + request.runId() + "/reject");
        String detailUrl = buildActionUrl(request.runId(), properties, "/quick-ai/approvals/" + request.runId());
        if ("text".equalsIgnoreCase(properties.getMsgType())) {
            return new WecomApprovalMessagePayload(
                    "text",
                    new WecomApprovalMessagePayload.TextMessage(
                            """
                                    收到审批请求
                                    标题：%s
                                    内容：%s
                                    runId：%s
                                    详情：%s
                                    通过：%s
                                    拒绝：%s
                                    """.formatted(request.title(), request.message(), request.runId(), detailUrl, approveUrl, rejectUrl),
                            properties.getMentionedList(),
                            properties.getMentionedMobileList()),
                    null);
        }
        return new WecomApprovalMessagePayload(
                "markdown",
                null,
                new WecomApprovalMessagePayload.MarkdownMessage("""
                        ## 收到审批请求
                        > 标题：<font color="info">%s</font>
                        > 内容：%s
                        > runId：`%s`

                        [查看详情](%s)

                        [审批通过](%s)

                        [审批拒绝](%s)
                        """.formatted(request.title(), request.message(), request.runId(), detailUrl, approveUrl, rejectUrl)));
    }

    private String buildActionUrl(String runId,
                                  QuickAiWecomApprovalNotifierProperties properties,
                                  String defaultPath) {
        String baseUrl = properties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return runId;
        }
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalized + defaultPath;
    }

}
