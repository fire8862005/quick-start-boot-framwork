package org.dw.ai.approval.feishu;

import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.feishu.config.QuickAiFeishuApprovalNotifierProperties;
import org.dw.ai.approval.feishu.model.FeishuApprovalMessagePayload;

/**
 * 飞书审批消息构造器。
 */
public class FeishuApprovalMessageFactory {

    public FeishuApprovalMessagePayload create(ApprovalRequest request, QuickAiFeishuApprovalNotifierProperties properties) {
        String detailUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId());
        String approveUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId() + "/approve");
        String rejectUrl = buildActionUrl(properties, "/quick-ai/approvals/" + request.runId() + "/reject");
        if ("text".equalsIgnoreCase(properties.getMsgType())) {
            return new FeishuApprovalMessagePayload(
                    "text",
                    new FeishuApprovalMessagePayload.TextContent(
                            """
                                    收到审批请求
                                    标题：%s
                                    内容：%s
                                    runId：%s
                                    详情：%s
                                    通过：%s
                                    拒绝：%s
                                    """.formatted(request.title(), request.message(), request.runId(), detailUrl, approveUrl, rejectUrl),
                            null));
        }
        FeishuApprovalMessagePayload.PostLanguage postLanguage = new FeishuApprovalMessagePayload.PostLanguage(
                "收到审批请求",
                List.of(
                        List.of(new FeishuApprovalMessagePayload.PostElement("text", "标题：" + request.title(), null)),
                        List.of(new FeishuApprovalMessagePayload.PostElement("text", "内容：" + request.message(), null)),
                        List.of(new FeishuApprovalMessagePayload.PostElement("text", "runId：" + request.runId(), null)),
                        List.of(new FeishuApprovalMessagePayload.PostElement("a", "查看详情", detailUrl)),
                        List.of(new FeishuApprovalMessagePayload.PostElement("a", "审批通过", approveUrl)),
                        List.of(new FeishuApprovalMessagePayload.PostElement("a", "审批拒绝", rejectUrl))));
        return new FeishuApprovalMessagePayload(
                "post",
                new FeishuApprovalMessagePayload.TextContent(
                        null,
                        new FeishuApprovalMessagePayload.PostContent(Map.of("zh_cn", postLanguage))));
    }

    private String buildActionUrl(QuickAiFeishuApprovalNotifierProperties properties, String defaultPath) {
        String baseUrl = properties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return defaultPath;
        }
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalized + defaultPath;
    }

}
