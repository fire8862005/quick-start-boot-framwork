package org.dw.reliablemessage.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageNormalizer;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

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

    @Bean
    @ConditionalOnMissingBean
    @Conditional(NoopTraceBridgeCondition.class)
    public ReliableMessageTraceContextBridge reliableMessageTraceContextBridge() {
        return ReliableMessageTraceContextBridge.NO_OP;
    }

    @Bean(name = "reliableMessageProviderConstraintValidator")
    @ConditionalOnMissingBean(name = "reliableMessageProviderConstraintValidator")
    public ReliableMessageProviderConstraintValidator reliableMessageProviderConstraintValidator(
            ApplicationContext applicationContext) {
        return new ReliableMessageProviderConstraintValidator(applicationContext);
    }

    static class NoopTraceBridgeCondition extends AnyNestedCondition {

        NoopTraceBridgeCondition() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnMissingClass("org.dw.reliablemessage.observability.OpenTelemetryReliableMessageTraceContextBridge")
        static class ObservabilityModuleMissing {
        }

        @ConditionalOnProperty(prefix = "quick.reliable-message.observability", name = "enabled", havingValue = "false")
        static class ObservabilityDisabled {
        }
    }
}
