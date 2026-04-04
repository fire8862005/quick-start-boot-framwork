package org.dw.ai.approval.wecom.autoconfigure;

import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.wecom.WecomApprovalMessageFactory;
import org.dw.ai.approval.wecom.WecomApprovalNotificationSender;
import org.dw.ai.approval.wecom.config.QuickAiWecomApprovalNotifierProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * 企业微信审批通知自动装配。
 */
@AutoConfiguration
@ConditionalOnClass(RestClient.class)
@EnableConfigurationProperties(QuickAiWecomApprovalNotifierProperties.class)
@ConditionalOnProperty(prefix = "quick.ai.approval.notification.wecom", name = "enabled", havingValue = "true")
public class QuickAiWecomApprovalNotifierAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public WecomApprovalMessageFactory wecomApprovalMessageFactory() {
        return new WecomApprovalMessageFactory();
    }

    @Bean
    @ConditionalOnMissingBean(name = "wecomApprovalNotificationSender")
    public ApprovalNotificationSender wecomApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                                                      QuickAiWecomApprovalNotifierProperties properties,
                                                                      WecomApprovalMessageFactory messageFactory) {
        return new WecomApprovalNotificationSender(restClientBuilder, properties, messageFactory);
    }

}
