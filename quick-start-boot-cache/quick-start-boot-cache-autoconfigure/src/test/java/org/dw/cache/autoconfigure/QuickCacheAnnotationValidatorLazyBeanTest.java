package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

class QuickCacheAnnotationValidatorLazyBeanTest {

    @Test
    void shouldNotInstantiateLazyBeanDuringValidation() {
        AtomicInteger createCount = new AtomicInteger();
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
                .withBean(AtomicInteger.class, () -> createCount)
                .withUserConfiguration(LazyConfiguration.class)
                .run(context -> assertThat(createCount).hasValue(0));
    }

    @Configuration(proxyBeanMethods = false)
    static class LazyConfiguration {

        @Bean
        @Lazy
        ExpensiveBean expensiveBean(AtomicInteger createCount) {
            createCount.incrementAndGet();
            return new ExpensiveBean();
        }
    }

    static class ExpensiveBean {
    }
}
