package org.dw.ai.approval.dingtalk.config;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 钉钉审批通知配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.approval.notification.dingtalk")
public class QuickAiDingtalkApprovalNotifierProperties {

    /**
     * 是否启用钉钉审批通知。
     */
    private boolean enabled = false;

    /**
     * 钉钉群机器人的 webhook 地址。
     */
    private String webhookUrl;

    /**
     * 消息类型，支持 text 与 markdown。
     */
    private String msgType = "markdown";

    /**
     * 审批详情页基础地址；为空时消息中只展示 runId。
     */
    private String publicBaseUrl;

    /**
     * 需要 @ 的手机号列表。
     */
    private List<String> atMobiles = new ArrayList<>();

    /**
     * 需要 @ 的用户 id 列表。
     */
    private List<String> atUserIds = new ArrayList<>();

    /**
     * 是否 @ 全体。
     */
    private boolean atAll = false;

    /**
     * HTTP 连接超时，单位毫秒。
     */
    private int connectTimeoutMillis = 3_000;

    /**
     * HTTP 读取超时，单位毫秒。
     */
    private int readTimeoutMillis = 10_000;

}
