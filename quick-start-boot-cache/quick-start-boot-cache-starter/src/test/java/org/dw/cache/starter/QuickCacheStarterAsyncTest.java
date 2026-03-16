package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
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

import reactor.core.publisher.Mono;

class QuickCacheStarterAsyncTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withUserConfiguration(AsyncConfiguration.class);

    @Test
    void shouldCacheCompletionStageResult() {
        contextRunner.run(context -> {
            AsyncService service = context.getBean(AsyncService.class);

            assertThat(service.findStage("42").toCompletableFuture().join()).isEqualTo("stage-42");
            assertThat(service.findStage("42").toCompletableFuture().join()).isEqualTo("stage-42");
            assertThat(service.stageInvocationCount()).isEqualTo(1);
        });
    }

    @Test
    void shouldCacheMonoResult() {
        contextRunner.run(context -> {
            AsyncService service = context.getBean(AsyncService.class);

            assertThat(service.findMono("42").block()).isEqualTo("mono-42");
            assertThat(service.findMono("42").block()).isEqualTo("mono-42");
            assertThat(service.monoInvocationCount()).isEqualTo(1);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class AsyncConfiguration {

        @Bean
        AsyncService asyncService() {
            return new AsyncService();
        }
    }

    @QuickCacheConfig(cacheName = "async")
    static class AsyncService {
        private final AtomicInteger stageCounter = new AtomicInteger();
        private final AtomicInteger monoCounter = new AtomicInteger();

        @QuickCacheable(key = "'stage:' + #id")
        public CompletionStage<String> findStage(String id) {
            stageCounter.incrementAndGet();
            return CompletableFuture.completedFuture("stage-" + id);
        }

        @QuickCacheable(key = "'mono:' + #id")
        public Mono<String> findMono(String id) {
            monoCounter.incrementAndGet();
            return Mono.just("mono-" + id);
        }

        int stageInvocationCount() {
            return stageCounter.get();
        }

        int monoInvocationCount() {
            return monoCounter.get();
        }
    }
}
