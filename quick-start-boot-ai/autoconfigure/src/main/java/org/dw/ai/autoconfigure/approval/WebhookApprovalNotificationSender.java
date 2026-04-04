package org.dw.ai.autoconfigure.approval;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 基于 webhook 的审批通知发送器。
 */
public class WebhookApprovalNotificationSender implements ApprovalNotificationSender {

    private final RestClient restClient;

    private final String webhookUrl;

    public WebhookApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                             String webhookUrl,
                                             int connectTimeoutMillis,
                                             int readTimeoutMillis) {
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(connectTimeoutMillis, readTimeoutMillis))
                .build();
        this.webhookUrl = webhookUrl;
    }

    @Override
    public void send(ApprovalRequest request) {
        this.restClient.post()
                .uri(this.webhookUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

    private SimpleClientHttpRequestFactory requestFactory(int connectTimeoutMillis, int readTimeoutMillis) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMillis);
        requestFactory.setReadTimeout(readTimeoutMillis);
        return requestFactory;
    }

}
