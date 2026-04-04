package org.dw.ai.approval.dingtalk.model;

import java.util.List;

/**
 * 钉钉机器人消息载荷。
 */
public record DingtalkApprovalMessagePayload(
        String msgtype,
        TextBody text,
        MarkdownBody markdown,
        AtBody at) {

    public record TextBody(String content) {
    }

    public record MarkdownBody(String title, String text) {
    }

    public record AtBody(
            List<String> atMobiles,
            List<String> atUserIds,
            boolean isAtAll) {
    }

}
