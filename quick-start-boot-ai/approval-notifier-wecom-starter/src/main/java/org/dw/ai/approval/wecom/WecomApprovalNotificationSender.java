package org.dw.ai.approval.wecom;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.wecom.config.QuickAiWecomApprovalNotifierProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 企业微信群机器人审批通知发送器。
 */
public class WecomApprovalNotificationSender implements ApprovalNotificationSender {

    private final RestClient restClient;

    private final QuickAiWecomApprovalNotifierProperties properties;

    private final WecomApprovalMessageFactory messageFactory;

    public WecomApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                           QuickAiWecomApprovalNotifierProperties properties,
                                           WecomApprovalMessageFactory messageFactory) {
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

    private SimpleClientHttpRequestFactory requestFactory(QuickAiWecomApprovalNotifierProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMillis());
        requestFactory.setReadTimeout(properties.getReadTimeoutMillis());
        return requestFactory;
    }

}
