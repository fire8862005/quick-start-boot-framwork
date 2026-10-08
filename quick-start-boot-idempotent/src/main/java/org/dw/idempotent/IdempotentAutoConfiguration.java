package org.dw.idempotent;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;

@AutoConfiguration(afterName = { "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration",
        "org.redisson.spring.starter.RedissonAutoConfigurationV2" })
@ConditionalOnProperty(prefix = "quick.start.boot.idempotent", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(IdempotentProperties.class)
public class IdempotentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentOperations.class)
    IdempotentOperations idempotentOperations(StringRedisTemplate redis, IdempotentProperties properties) {
        return new RedisIdempotentOperations(redis, properties.keyPrefix());
    }

    @Bean
    @ConditionalOnMissingBean(IdempotentAspect.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.idempotent", name = "annotation-enabled", havingValue = "true",
            matchIfMissing = true)
    IdempotentAspect idempotentAspect(IdempotentOperations operations, Environment environment,
            IdempotentProperties properties, BeanFactory beanFactory) {
        return new IdempotentAspect(operations, environment, properties.order(), beanFactory);
    }

}
