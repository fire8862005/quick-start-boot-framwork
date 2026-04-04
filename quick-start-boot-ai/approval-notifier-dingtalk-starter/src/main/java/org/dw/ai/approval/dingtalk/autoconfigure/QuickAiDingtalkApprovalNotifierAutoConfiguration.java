package org.dw.ai.approval.dingtalk.autoconfigure;

import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.approval.dingtalk.DingtalkApprovalMessageFactory;
import org.dw.ai.approval.dingtalk.DingtalkApprovalNotificationSender;
import org.dw.ai.approval.dingtalk.config.QuickAiDingtalkApprovalNotifierProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * 钉钉审批通知自动装配。
 */
@AutoConfiguration
@ConditionalOnClass(RestClient.class)
@EnableConfigurationProperties(QuickAiDingtalkApprovalNotifierProperties.class)
@ConditionalOnProperty(prefix = "quick.ai.approval.notification.dingtalk", name = "enabled", havingValue = "true")
public class QuickAiDingtalkApprovalNotifierAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DingtalkApprovalMessageFactory dingtalkApprovalMessageFactory() {
        return new DingtalkApprovalMessageFactory();
    }

    @Bean
    @ConditionalOnMissingBean(name = "dingtalkApprovalNotificationSender")
    public ApprovalNotificationSender dingtalkApprovalNotificationSender(RestClient.Builder restClientBuilder,
                                                                         QuickAiDingtalkApprovalNotifierProperties properties,
                                                                         DingtalkApprovalMessageFactory messageFactory) {
        return new DingtalkApprovalNotificationSender(restClientBuilder, properties, messageFactory);
    }

}
