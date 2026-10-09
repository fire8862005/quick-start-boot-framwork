package org.dw.idempotent;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;

@AutoConfiguration(afterName = { "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration",
        "org.redisson.spring.starter.RedissonAutoConfigurationV2" })
@ConditionalOnProperty(prefix = "quick.start.boot.idempotent", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(IdempotentProperties.class)
public class IdempotentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentAnnotationValidator.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.idempotent", name = "annotation-enabled", havingValue = "true",
            matchIfMissing = true)
    IdempotentAnnotationValidator idempotentAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
            Environment environment) {
        return new IdempotentAnnotationValidator(beanFactory, environment);
    }

    @Bean
    @ConditionalOnMissingBean(IdempotentOperations.class)
    IdempotentOperations idempotentOperations(StringRedisTemplate redis, IdempotentProperties properties) {
        return new RedisIdempotentOperations(redis, properties.keyPrefix());
    }

    @Bean
    @ConditionalOnMissingBean(IdempotentAdvisor.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.idempotent", name = "annotation-enabled", havingValue = "true",
            matchIfMissing = true)
    IdempotentAdvisor idempotentAdvisor(IdempotentOperations operations, Environment environment,
            IdempotentProperties properties, BeanFactory beanFactory) {
        return new IdempotentAdvisor(operations, environment, properties.order(), beanFactory);
    }

}
