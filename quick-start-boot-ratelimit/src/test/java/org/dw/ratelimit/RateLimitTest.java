package org.dw.ratelimit;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import quick.start.boot.core.aop.MethodKeySupport;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RateLimitTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, RateLimitAutoConfiguration.class));

    @Test
    void disabledByDefaultAndCustomImplementationNeedsNoRedis() {
        runner.run(context -> assertThat(context).doesNotHaveBean(RateLimitOperations.class));
        runner
            .withPropertyValues("quick.start.boot.ratelimit.enabled=true",
                    "quick.start.boot.ratelimit.annotation-enabled=false")
            .withBean(RateLimitOperations.class, () -> request -> new RateLimitResult(true, 0, request.window()))
            .run(context -> {
                assertThat(context).hasSingleBean(RateLimitOperations.class);
                assertThat(context).doesNotHaveBean(RateLimitAdvisor.class);
            });
    }

    @Test
    void defaultImplementationUsesManagedTemplateAndInvalidConfigurationFailsFast() {
        runner.withPropertyValues("quick.start.boot.ratelimit.enabled=true")
            .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
            .run(context -> assertThat(context.getBean(RateLimitOperations.class))
                .isInstanceOf(RedisRateLimitOperations.class));
        runner.withPropertyValues("quick.start.boot.ratelimit.enabled=true", "quick.start.boot.ratelimit.limit=0")
            .withBean(RateLimitOperations.class, () -> request -> new RateLimitResult(true, 0, request.window()))
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void annotationResolvesKeysAndPropertiesAndRejectsBeforeBusinessCall() {
        AtomicInteger calls = new AtomicInteger();
        runner.withPropertyValues("quick.start.boot.ratelimit.enabled=true", "quick.start.boot.ratelimit.limit=2")
            .withBean(RateLimitOperations.class, () -> request -> {
                assertThat(request.resource()).isEqualTo("orders");
                assertThat(request.key()).isEqualTo("user-1");
                assertThat(request.limit()).isEqualTo(2);
                return new RateLimitResult(calls.incrementAndGet() == 1, 0, Duration.ofSeconds(1));
            })
            .withBean(Service.class)
            .run(context -> {
                Service service = context.getBean(Service.class);
                assertThat(service.call("user-1")).isEqualTo(1);
                assertThatThrownBy(() -> service.call("user-1"))
                    .isInstanceOfSatisfying(RateLimitExceededException.class, failure -> {
                        assertThat(failure.getErrorCode()).isEqualTo("3001");
                        assertThat(failure.getResource()).isEqualTo("orders");
                        assertThat(failure.getResult()).isEqualTo(new RateLimitResult(false, 0, Duration.ofSeconds(1)));
                    });
                assertThat(service.count()).isEqualTo(1);
            });
    }

    @Test
    @SuppressWarnings("unchecked")
    void mapsRedisDecisionAndPropagatesRedisFailure() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(List.of(0L, 0L, 123L));
        var operations = new RedisRateLimitOperations(redis, "test:");
        var request = new RateLimitRequest("orders", "user", 2, Duration.ofSeconds(1));
        assertThat(operations.acquire(request)).isEqualTo(new RateLimitResult(false, 0, Duration.ofMillis(123)));
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
            .thenThrow(new IllegalStateException("offline"));
        assertThatThrownBy(() -> operations.acquire(request)).hasMessage("offline");
        assertThat(MethodKeySupport.digest("ab", "c")).isNotEqualTo(MethodKeySupport.digest("a", "bc"));
        assertThatThrownBy(() -> new RateLimitRequest("orders", "", 0, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    static class Service {

        final AtomicInteger calls = new AtomicInteger();

        @RateLimit(resource = "orders", key = "#p0")
        public int call(String user) {
            return calls.incrementAndGet();
        }

        public int count() {
            return calls.get();
        }

    }

    @Test
    void annotationReadsCurrentThreadContextThroughSpringBean() {
        var identity = new Identity();
        runner.withPropertyValues("quick.start.boot.ratelimit.enabled=true")
            .withBean("identity", Identity.class, () -> identity)
            .withBean(ContextService.class)
            .withBean(RateLimitOperations.class, () -> request -> {
                assertThat(request.key()).isEqualTo(identity.current());
                return new RateLimitResult(true, 1, Duration.ofSeconds(1));
            })
            .run(context -> {
                try {
                    identity.value.set("user-1");
                    assertThat(context.getBean(ContextService.class).call()).isEqualTo("ok");
                    identity.value.set("user-2");
                    assertThat(context.getBean(ContextService.class).call()).isEqualTo("ok");
                    identity.value.remove();
                    assertThatThrownBy(() -> context.getBean(ContextService.class).call())
                        .isInstanceOf(IllegalArgumentException.class);
                }
                finally {
                    identity.value.remove();
                }
            });
    }

    public static class Identity {

        final ThreadLocal<String> value = new ThreadLocal<>();

        public String current() {
            return value.get();
        }

    }

    static class ContextService {

        @RateLimit(resource = "context", key = "@identity.current()")
        public String call() {
            return "ok";
        }

    }

}
