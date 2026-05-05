package org.dw.reliablemessage.lock.redisson.config;

import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.dw.reliablemessage.lock.redisson.RedissonDistributedExecutionLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

/**
 * Redisson 分布式锁自动装配。
 */
@AutoConfiguration
@Conditional(RedissonReliableMessageLockAutoConfiguration.RedissonProducerStarterCondition.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedissonReliableMessageLockAutoConfiguration {

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    public DistributedExecutionLock distributedExecutionLock(RedissonClient redissonClient) {
        return new RedissonDistributedExecutionLock(redissonClient);
    }

    static class RedissonProducerStarterCondition extends AnyNestedCondition {

        RedissonProducerStarterCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker")
        static class KafkaProducerStarter {
        }

        @ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker")
        static class PulsarProducerStarter {
        }

        @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker")
        static class RabbitmqProducerStarter {
        }

        @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker")
        static class RocketmqProducerStarter {
        }
    }
}
