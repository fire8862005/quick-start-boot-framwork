package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.core.guard.CacheGuard;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class QuickCacheAsyncFailureGuardTest {

    private final RecordingGuard recordingGuard = new RecordingGuard();

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
        .withUserConfiguration(FailureConfiguration.class)
        .withBean(CacheGuard.class, () -> recordingGuard);

    @Test
    void shouldReportFailureWhenCompletionStageCompletesExceptionally() {
        contextRunner.run(context -> {
            FailingAsyncService service = context.getBean(FailingAsyncService.class);

            try {
                service.fail("42").toCompletableFuture().join();
            }
            catch (CompletionException ignored) {
            }

            assertThat(recordingGuard.failureCount).isEqualTo(1);
            assertThat(recordingGuard.successCount).isEqualTo(0);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class FailureConfiguration {

        @Bean
        FailingAsyncService failingAsyncService() {
            return new FailingAsyncService();
        }

    }

    @QuickCacheConfig(cacheName = "async-failure")
    static class FailingAsyncService {

        @QuickCacheable(key = "#id")
        public CompletionStage<String> fail(String id) {
            return CompletableFuture.failedStage(new IllegalStateException("boom"));
        }

    }

    static class RecordingGuard implements CacheGuard {

        private int successCount;

        private int failureCount;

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
            failureCount++;
        }

    }

}
