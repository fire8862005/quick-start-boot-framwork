package org.dw.reliablemessage.core.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

/**
 * reliable-message runtime role 条件测试。
 */
class ReliableMessageRuntimeRoleConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner();

    @Test
    void shouldMatchProducerRoleWhenNeutralResourceExists() {
        contextRunner.withUserConfiguration(ProducerRoleConfiguration.class)
                .run(context -> assertThat(context).hasBean("producerRoleBean"));
    }

    @Test
    void shouldMatchConsumerRoleWhenNeutralResourceExists() {
        contextRunner.withUserConfiguration(ConsumerRoleConfiguration.class)
                .run(context -> assertThat(context).hasBean("consumerRoleBean"));
    }

    @Configuration(proxyBeanMethods = false)
    @Conditional(ReliableMessageProducerRuntimeCondition.class)
    static class ProducerRoleConfiguration {

        @Bean
        String producerRoleBean() {
            return "producer";
        }
    }

    @Configuration(proxyBeanMethods = false)
    @Conditional(ReliableMessageConsumerRuntimeCondition.class)
    static class ConsumerRoleConfiguration {

        @Bean
        String consumerRoleBean() {
            return "consumer";
        }
    }
}
