package org.dw.ai.approval.wecom.config;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 企业微信审批通知配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.approval.notification.wecom")
public class QuickAiWecomApprovalNotifierProperties {

    /**
     * 是否启用企业微信审批通知。
     */
    private boolean enabled = false;

    /**
     * 企业微信群机器人的 webhook 地址。
     */
    private String webhookUrl;

    /**
     * 消息类型，支持 text 和 markdown。
     */
    private String msgType = "markdown";

    /**
     * 需要 @ 的成员 userid 列表。
     */
    private List<String> mentionedList = new ArrayList<>();

    /**
     * 需要 @ 的手机号列表。
     */
    private List<String> mentionedMobileList = new ArrayList<>();

    /**
     * 审批详情页基础地址；优先于全局 publicBaseUrl。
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
