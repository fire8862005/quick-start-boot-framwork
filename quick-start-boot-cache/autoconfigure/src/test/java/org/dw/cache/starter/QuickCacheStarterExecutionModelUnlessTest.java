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

class QuickCacheStarterExecutionModelUnlessTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
        .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldApplyUnlessToAsyncAndReactiveMethods() {
        contextRunner.run(context -> {
            ExecutionModelService service = context.getBean(ExecutionModelService.class);

            assertThat(service.async("42").toCompletableFuture().join()).isEqualTo("skip-42");
            assertThat(service.async("42").toCompletableFuture().join()).isEqualTo("skip-42");
            assertThat(service.reactive("42").block()).isEqualTo("skip-42");
            assertThat(service.reactive("42").block()).isEqualTo("skip-42");
            assertThat(service.asyncLoads()).isEqualTo(2);
            assertThat(service.reactiveLoads()).isEqualTo(2);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {

        @Bean
        ExecutionModelService executionModelService() {
            return new ExecutionModelService();
        }

    }

    @QuickCacheConfig(cacheName = "unless-model")
    static class ExecutionModelService {

        private final AtomicInteger asyncLoads = new AtomicInteger();

        private final AtomicInteger reactiveLoads = new AtomicInteger();

        @QuickCacheable(key = "'async-' + #id", unless = "#result.startsWith('skip')")
        CompletionStage<String> async(String id) {
            asyncLoads.incrementAndGet();
            return CompletableFuture.completedFuture("skip-" + id);
        }

        @QuickCacheable(key = "'reactive-' + #id", unless = "#result.startsWith('skip')")
        Mono<String> reactive(String id) {
            return Mono.fromSupplier(() -> {
                reactiveLoads.incrementAndGet();
                return "skip-" + id;
            });
        }

        int asyncLoads() {
            return asyncLoads.get();
        }

        int reactiveLoads() {
            return reactiveLoads.get();
        }

    }

}
