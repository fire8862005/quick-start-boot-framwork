package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.core.guard.CacheGuard;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class QuickCacheGuardHitBypassTest {

    @Test
    void shouldOnlyReportGuardSuccessForActualLoad() {
        RecordingGuard guard = new RecordingGuard();
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
                .withBean(CacheGuard.class, () -> guard)
                .withUserConfiguration(GuardConfiguration.class)
                .run(context -> {
                    GuardedService service = context.getBean(GuardedService.class);
                    assertThat(service.find("42")).isEqualTo("value-42");
                    assertThat(service.find("42")).isEqualTo("value-42");
                    assertThat(guard.successCount).isEqualTo(1);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class GuardConfiguration {

        @Bean
        GuardedService guardedService() {
            return new GuardedService();
        }
    }

    @QuickCacheConfig(cacheName = "guarded")
    static class GuardedService {
        @QuickCacheable(key = "#id")
        public String find(String id) {
            return "value-" + id;
        }
    }

    static class RecordingGuard implements CacheGuard {
        private int successCount;

        @Override
        public boolean allow(String resourceName) {
            return true;
        }

        @Override
        public void onSuccess(String resourceName) {
            successCount++;
        }

        @Override
        public void onFailure(String resourceName, Throwable failure) {
        }
    }
}
