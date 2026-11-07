package org.dw.idempotent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.dw.ratelimit.RateLimit;
import org.dw.ratelimit.RateLimitAutoConfiguration;
import org.dw.ratelimit.RateLimitExceededException;
import org.dw.ratelimit.RateLimitOperations;
import org.dw.ratelimit.RateLimitResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RequestControlCompositionTest {

    @Test
    @SuppressWarnings("unchecked")
    void defaultsApplyRateLimitThenIdempotencyAndConfirmOnlyAfterBusinessCommit() {
        List<String> events = new ArrayList<>();
        var manager = new IdempotentTransactionTest.TestTransactionManager();
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        var acquisitions = new AtomicInteger();
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(invocation -> {
            events.add("acquire");
            return acquisitions.incrementAndGet() == 1;
        });
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenAnswer(invocation -> {
            assertThat(manager.commits).hasValue(1);
            events.add("confirm");
            return 1L;
        });
        var permits = new AtomicInteger();
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, RateLimitAutoConfiguration.class,
                    IdempotentAutoConfiguration.class))
            .withUserConfiguration(Transactions.class)
            .withPropertyValues("quick.start.boot.ratelimit.enabled=true", "quick.start.boot.idempotent.enabled=true")
            .withBean(PlatformTransactionManager.class, () -> manager)
            .withBean(StringRedisTemplate.class, () -> redis)
            .withBean(RateLimitOperations.class, () -> request -> {
                events.add("limit");
                return new RateLimitResult(permits.incrementAndGet() <= 2, 0, Duration.ofSeconds(1));
            })
            .withBean(ControlledService.class, () -> new ControlledService(events))
            .run(context -> {
                assertThat(context).hasNotFailed();
                var service = context.getBean(ControlledService.class);
                assertThat(service.call("request-1")).isEqualTo(1);
                assertThat(events).containsExactly("limit", "acquire", "business", "confirm");
                events.clear();
                assertThatThrownBy(() -> service.call("request-1")).isInstanceOf(DuplicateExecutionException.class);
                assertThat(events).containsExactly("limit", "acquire");
                events.clear();
                assertThatThrownBy(() -> service.call("request-1")).isInstanceOf(RateLimitExceededException.class);
                assertThat(events).containsExactly("limit");
                assertThat(service.count()).isEqualTo(1);
                assertThat(manager.commits).hasValue(1);
            });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class Transactions {

    }

    static class ControlledService {

        private final List<String> events;

        private int calls;

        ControlledService(List<String> events) {
            this.events = events;
        }

        @RateLimit(resource = "orders")
        @Idempotent(resource = "orders", key = "#p0")
        @Transactional
        public int call(String requestId) {
            events.add("business");
            return ++calls;
        }

        public int count() {
            return calls;
        }

    }

}
