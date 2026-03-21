package org.dw.reliablemessage.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * 可靠消息通用自动装配。
 */
@AutoConfiguration
@EnableConfigurationProperties(ReliableMessageProperties.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReliableMessageCommonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageDigestGenerator reliableMessageDigestGenerator(ObjectMapper objectMapper) {
        return new ReliableMessageDigestGenerator(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageNormalizer reliableMessageNormalizer(ReliableMessageDigestGenerator digestGenerator,
                                                               ReliableMessageProperties properties) {
        return new ReliableMessageNormalizer(digestGenerator, properties.getSourceSystem());
    }

    @Bean
    @ConditionalOnMissingBean
    public ReliableMessageRecordFactory reliableMessageRecordFactory(ReliableMessageDigestGenerator digestGenerator) {
        return new ReliableMessageRecordFactory(digestGenerator);
    }

    @Bean(name = "reliableMessageProviderConstraintValidator")
    @ConditionalOnMissingBean(name = "reliableMessageProviderConstraintValidator")
    public ReliableMessageProviderConstraintValidator reliableMessageProviderConstraintValidator(
            ApplicationContext applicationContext) {
        return new ReliableMessageProviderConstraintValidator(applicationContext);
    }
}
