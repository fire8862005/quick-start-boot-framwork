package org.dw.ai.approval.dingtalk;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.dingtalk.config.QuickAiDingtalkApprovalNotifierProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 钉钉群机器人审批通知发送器。
 */
public class DingtalkApprovalNotificationSender implements ApprovalNotificationSender {

    private final RestClient restClient;

    private final QuickAiDingtalkApprovalNotifierProperties properties;

    private final DingtalkApprovalMessageFactory messageFactory;

    public DingtalkApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                              QuickAiDingtalkApprovalNotifierProperties properties,
                                              DingtalkApprovalMessageFactory messageFactory) {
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

    private SimpleClientHttpRequestFactory requestFactory(QuickAiDingtalkApprovalNotifierProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMillis());
        requestFactory.setReadTimeout(properties.getReadTimeoutMillis());
        return requestFactory;
    }

}
