package org.dw.ratelimit;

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
@ConditionalOnProperty(prefix = "quick.start.boot.ratelimit", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RateLimitAnnotationValidator.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.ratelimit", name = "annotation-enabled", havingValue = "true",
            matchIfMissing = true)
    RateLimitAnnotationValidator rateLimitAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
            Environment environment) {
        return new RateLimitAnnotationValidator(beanFactory, environment);
    }

    @Bean
    @ConditionalOnMissingBean(RateLimitOperations.class)
    RateLimitOperations rateLimitOperations(StringRedisTemplate redis, RateLimitProperties properties) {
        return new RedisRateLimitOperations(redis, properties.keyPrefix());
    }

    @Bean
    @ConditionalOnMissingBean(RateLimitAdvisor.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.ratelimit", name = "annotation-enabled", havingValue = "true",
            matchIfMissing = true)
    RateLimitAdvisor rateLimitAdvisor(RateLimitOperations operations, Environment environment,
            RateLimitProperties properties, BeanFactory beanFactory) {
        return new RateLimitAdvisor(operations, environment, properties.order(), beanFactory);
    }

}
