package org.dw.ai.approval.feishu.model;

import java.util.List;

/**
 * 飞书机器人消息载荷。
 */
public record FeishuApprovalMessagePayload(
        String msg_type,
        TextContent content) {

    public record TextContent(
            String text,
            PostContent post) {
    }

    public record PostContent(java.util.Map<String, PostLanguage> post) {
    }

    public record PostLanguage(
            String title,
            List<List<PostElement>> content) {
    }

    public record PostElement(
            String tag,
            String text,
            String href) {
    }

}
