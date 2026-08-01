package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

class QuickCacheStarterAsyncSingleFlightTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
        .withUserConfiguration(AsyncSingleFlightConfiguration.class);

    @Test
    void shouldInvokeAsyncLoaderOnlyOnceForConcurrentRequests() {
        contextRunner.run(context -> {
            AsyncSingleFlightService service = context.getBean(AsyncSingleFlightService.class);
            CountDownLatch startLatch = new CountDownLatch(1);
            var executor = Executors.newFixedThreadPool(2);
            try {
                CompletableFuture<String> first = CompletableFuture
                    .supplyAsync(() -> join(service.find("42"), startLatch), executor);
                CompletableFuture<String> second = CompletableFuture
                    .supplyAsync(() -> join(service.find("42"), startLatch), executor);
                startLatch.countDown();

                assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("value-42");
                assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo("value-42");
                assertThat(service.invocationCount()).isEqualTo(1);
            }
            finally {
                executor.shutdownNow();
            }
        });
    }

    private String join(CompletionStage<String> stage, CountDownLatch latch) {
        try {
            latch.await(2, TimeUnit.SECONDS);
            return stage.toCompletableFuture().join();
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interruptedException);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class AsyncSingleFlightConfiguration {

        @Bean
        AsyncSingleFlightService asyncSingleFlightService() {
            return new AsyncSingleFlightService();
        }

    }

    @QuickCacheConfig(cacheName = "async-single-flight")
    static class AsyncSingleFlightService {

        private final AtomicInteger counter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public CompletionStage<String> find(String id) {
            int invocation = counter.incrementAndGet();
            return CompletableFuture.supplyAsync(() -> {
                try {
                    Thread.sleep(200L);
                }
                catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                }
                return "value-" + id;
            });
        }

        int invocationCount() {
            return counter.get();
        }

    }

}
