package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.autoconfigure.QuickCacheAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class QuickCacheStarterSmokeTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withUserConfiguration(SmokeConfiguration.class);

    @Test
    void shouldCacheAnnotatedMethodResult() {
        contextRunner.run(context -> {
            DemoService service = context.getBean(DemoService.class);

            assertThat(service.find("42")).isEqualTo("user-42");
            assertThat(service.find("42")).isEqualTo("user-42");
            assertThat(service.invocationCount()).isEqualTo(1);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class SmokeConfiguration {

        @Bean
        DemoService demoService() {
            return new DemoService();
        }
    }

    @QuickCacheConfig(cacheName = "user")
    static class DemoService {
        private final AtomicInteger counter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            counter.incrementAndGet();
            return "user-" + id;
        }

        int invocationCount() {
            return counter.get();
        }
    }
}
