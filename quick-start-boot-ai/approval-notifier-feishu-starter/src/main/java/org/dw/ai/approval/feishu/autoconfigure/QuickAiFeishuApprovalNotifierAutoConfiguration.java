package org.dw.ai.approval.feishu.autoconfigure;

import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.feishu.FeishuApprovalMessageFactory;
import org.dw.ai.approval.feishu.FeishuApprovalNotificationSender;
import org.dw.ai.approval.feishu.config.QuickAiFeishuApprovalNotifierProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * 飞书审批通知自动装配。
 */
@AutoConfiguration
@ConditionalOnClass(RestClient.class)
@EnableConfigurationProperties(QuickAiFeishuApprovalNotifierProperties.class)
@ConditionalOnProperty(prefix = "quick.ai.approval.notification.feishu", name = "enabled", havingValue = "true")
public class QuickAiFeishuApprovalNotifierAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public FeishuApprovalMessageFactory feishuApprovalMessageFactory() {
        return new FeishuApprovalMessageFactory();
    }

    @Bean
    @ConditionalOnMissingBean(name = "feishuApprovalNotificationSender")
    public ApprovalNotificationSender feishuApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                                                       QuickAiFeishuApprovalNotifierProperties properties,
                                                                       FeishuApprovalMessageFactory messageFactory) {
        return new FeishuApprovalNotificationSender(restClientBuilder, properties, messageFactory);
    }

}
