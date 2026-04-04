package org.dw.ai.approval.feishu;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.feishu.config.QuickAiFeishuApprovalNotifierProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 飞书自定义机器人审批通知发送器。
 */
public class FeishuApprovalNotificationSender implements ApprovalNotificationSender {

    private final RestClient restClient;

    private final QuickAiFeishuApprovalNotifierProperties properties;

    private final FeishuApprovalMessageFactory messageFactory;

    public FeishuApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                            QuickAiFeishuApprovalNotifierProperties properties,
                                            FeishuApprovalMessageFactory messageFactory) {
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties))
                .build();
        this.properties = properties;
        this.messageFactory = messageFactory;
    }

    @Override
    public void send(ApprovalRequest request) {
        this.restClient.post()
                .uri(this.properties.getWebhookUrl())
                .contentType(MediaType.APPLICATION_JSON)
                .body(this.messageFactory.create(request, this.properties))
                .retrieve()
                .toBodilessEntity();
    }

    private SimpleClientHttpRequestFactory requestFactory(QuickAiFeishuApprovalNotifierProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMillis());
        requestFactory.setReadTimeout(properties.getReadTimeoutMillis());
        return requestFactory;
    }

}
