package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.port.CacheVersionService;
import org.dw.cache.autoconfigure.QuickCacheAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class QuickCacheStarterVersioningTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withPropertyValues("quick.cache.policies.default.versioning-enabled=true")
            .withUserConfiguration(VersioningConfiguration.class);

    @Test
    void shouldReadLatestVersionAfterPut() {
        contextRunner.run(context -> {
            VersioningService service = context.getBean(VersioningService.class);

            assertThat(service.find("42")).isEqualTo("value-42-v0");
            assertThat(service.findInvocationCount()).isEqualTo(1);

            assertThat(service.update("42")).isEqualTo("value-42-v1");
            assertThat(service.find("42")).isEqualTo("value-42-v1");
            assertThat(service.findInvocationCount()).isEqualTo(1);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class VersioningConfiguration {

        @Bean
        VersioningService versioningService() {
            return new VersioningService();
        }

        @Bean
        CacheVersionService cacheVersionService() {
            return new CacheVersionService() {
                private final AtomicInteger version = new AtomicInteger();

                @Override
                public String currentVersion(String cacheName, String entryKey) {
                    int current = version.get();
                    return current == 0 ? "" : String.valueOf(current);
                }

                @Override
                public String nextVersion(String cacheName, String entryKey) {
                    return String.valueOf(version.incrementAndGet());
                }
            };
        }
    }

    @QuickCacheConfig(cacheName = "versioned")
    static class VersioningService {
        private final AtomicInteger findCounter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            int count = findCounter.getAndIncrement();
            return count == 0 ? "value-" + id + "-v0" : "value-" + id + "-v1";
        }

        @QuickCachePut(key = "#id")
        public String update(String id) {
            return "value-" + id + "-v1";
        }

        int findInvocationCount() {
            return findCounter.get();
        }
    }
}
