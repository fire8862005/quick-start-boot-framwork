package org.dw.ai.approval.feishu.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 飞书审批通知配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.approval.notification.feishu")
public class QuickAiFeishuApprovalNotifierProperties {

    /**
     * 是否启用飞书审批通知。
     */
    private boolean enabled = false;

    /**
     * 飞书自定义机器人的 webhook 地址。
     */
    private String webhookUrl;

    /**
     * 消息类型，支持 text 与 post。
     */
    private String msgType = "post";

    /**
     * 审批详情页基础地址；为空时消息中只展示 runId。
     */
    private String publicBaseUrl;

    /**
     * HTTP 连接超时，单位毫秒。
     */
    private int connectTimeoutMillis = 3_000;

    /**
     * HTTP 读取超时，单位毫秒。
     */
    private int readTimeoutMillis = 10_000;

}
