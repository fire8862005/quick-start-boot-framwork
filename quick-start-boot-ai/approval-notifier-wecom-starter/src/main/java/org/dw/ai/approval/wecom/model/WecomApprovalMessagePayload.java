package org.dw.ai.approval.wecom.model;

import java.util.List;

/**
 * 企业微信群机器人消息载荷。
 */
public record WecomApprovalMessagePayload(
        String msgtype,
        TextMessage text,
        MarkdownMessage markdown) {

    public record TextMessage(
            String content,
            List<String> mentioned_list,
            List<String> mentioned_mobile_list) {
    }

    public record MarkdownMessage(String content) {
    }

}
