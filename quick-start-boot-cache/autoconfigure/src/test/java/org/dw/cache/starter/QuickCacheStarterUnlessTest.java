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

class QuickCacheStarterUnlessTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withUserConfiguration(UnlessConfiguration.class);

    @Test
    void shouldSkipCachingWhenUnlessMatches() {
        contextRunner.run(context -> {
            UnlessService service = context.getBean(UnlessService.class);

            assertThat(service.find("42")).isEqualTo("skip-42");
            assertThat(service.find("42")).isEqualTo("skip-42");
            assertThat(service.invocationCount()).isEqualTo(2);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class UnlessConfiguration {

        @Bean
        UnlessService unlessService() {
            return new UnlessService();
        }
    }

    @QuickCacheConfig(cacheName = "unless")
    static class UnlessService {
        private final AtomicInteger counter = new AtomicInteger();

        @QuickCacheable(key = "#id", unless = "#result.startsWith('skip')")
        public String find(String id) {
            counter.incrementAndGet();
            return "skip-" + id;
        }

        int invocationCount() {
            return counter.get();
        }
    }
}
