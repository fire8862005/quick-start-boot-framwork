package org.dw.idempotent;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IdempotentTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, IdempotentAutoConfiguration.class));

    private final IdempotentRequest request = new IdempotentRequest("orders", "order-1", Duration.ofSeconds(30),
            Duration.ofHours(24));

    @Test
    void disabledByDefaultAndCustomImplementationNeedsNoRedis() {
        runner.run(context -> assertThat(context).doesNotHaveBean(IdempotentOperations.class));
        runner
            .withPropertyValues("quick.start.boot.idempotent.enabled=true",
                    "quick.start.boot.idempotent.annotation-enabled=false")
            .withBean(IdempotentOperations.class, PassThrough::new)
            .run(context -> {
                assertThat(context).hasSingleBean(IdempotentOperations.class);
                assertThat(context).doesNotHaveBean(IdempotentAdvisor.class);
            });
    }

    @Test
    void defaultImplementationUsesManagedTemplateAndInvalidConfigurationFailsFast() {
        runner.withPropertyValues("quick.start.boot.idempotent.enabled=true")
            .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
            .run(context -> assertThat(context.getBean(IdempotentOperations.class))
                .isInstanceOf(RedisIdempotentOperations.class));
        runner
            .withPropertyValues("quick.start.boot.idempotent.enabled=true",
                    "quick.start.boot.idempotent.processing-timeout=0s")
            .withBean(IdempotentOperations.class, PassThrough::new)
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void annotationResolvesBusinessKeyAndRejectsAsyncBeforeExecution() {
        runner
            .withPropertyValues("quick.start.boot.idempotent.enabled=true", "quick.start.boot.idempotent.retention=2h")
            .withBean(IdempotentOperations.class, PassThrough::new)
            .withBean(Service.class)
            .run(context -> {
                assertThat(context.getBean(Service.class).call("order-1")).isEqualTo("ok");
                assertThatThrownBy(() -> context.getBean(Service.class).async("order-1"))
                    .isInstanceOf(IllegalArgumentException.class);
            });
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateNeverExecutesBusinessAndLeaseLossIsReported() throws Throwable {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false, true);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(0L);
        var operations = new RedisIdempotentOperations(redis, "test:");
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> operations.execute(request, calls::incrementAndGet))
            .isInstanceOfSatisfying(DuplicateExecutionException.class, failure -> {
                assertThat(failure.getErrorCode()).isEqualTo("3002");
                assertThat(failure.getResource()).isEqualTo("orders");
            });
        assertThat(calls).hasValue(0);
        assertThatThrownBy(() -> operations.execute(request, calls::incrementAndGet))
            .isInstanceOf(IdempotentLeaseLostException.class);
        assertThat(calls).hasValue(1);
        verify(redis, times(1)).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void successfulCompletionAndFailurePreserveOriginalError() throws Throwable {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(1L);
        var operations = new RedisIdempotentOperations(redis, "test:");
        assertThat(operations.execute(request, () -> "ok")).isEqualTo("ok");
        RuntimeException failure = new RuntimeException("business failure");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
            .thenThrow(new IllegalStateException("release failure"));
        assertThatThrownBy(() -> operations.execute(request, () -> {
            throw failure;
        })).isSameAs(failure).satisfies(error -> assertThat(error.getSuppressed()).hasSize(1));
    }

    @Test
    @SuppressWarnings("unchecked")
    void asynchronousActionDoesNotReleaseOrCompleteItsLease() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        var operations = new RedisIdempotentOperations(redis, "test:");
        assertThatThrownBy(() -> operations.execute(request, CompletableFuture::new))
            .isInstanceOf(IllegalArgumentException.class);
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void futureAndPublisherActionsDoNotReleaseOrCompleteTheirLeases() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        var operations = new RedisIdempotentOperations(redis, "test:");
        FutureTask<String> future = new FutureTask<>(() -> "async");
        assertThatThrownBy(() -> operations.execute(request, () -> future))
            .isInstanceOf(IllegalArgumentException.class);
        org.reactivestreams.Publisher<String> publisher = mock(org.reactivestreams.Publisher.class);
        assertThatThrownBy(() -> operations.execute(request, () -> publisher))
            .isInstanceOf(IllegalArgumentException.class);
        verify(redis, times(2)).opsForValue();
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void completionFailurePreservesLeaseAfterSuccessfulBusinessExecution() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        var failure = new IllegalStateException("Redis completion unavailable");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenThrow(failure);
        var operations = new RedisIdempotentOperations(redis, "test:");
        var calls = new AtomicInteger();
        assertThatThrownBy(() -> operations.execute(request, calls::incrementAndGet)).isSameAs(failure);
        assertThat(calls).hasValue(1);
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
    }

    static class PassThrough implements IdempotentOperations {

        @Override
        public <T> T execute(IdempotentRequest request, IdempotentAction<T> action) throws Throwable {
            assertThat(request.resource()).isEqualTo("orders");
            assertThat(request.key()).isEqualTo("order-1");
            assertThat(request.retention()).isEqualTo(Duration.ofHours(2));
            return action.execute();
        }

    }

    static class Service {

        @Idempotent(resource = "orders", key = "#p0")
        public String call(String orderId) {
            return "ok";
        }

        @Idempotent(resource = "orders", key = "#p0")
        public CompletableFuture<String> async(String orderId) {
            throw new AssertionError("Must not execute");
        }

    }

    @Test
    void annotationReadsRequestHeaderThroughSpringBean() {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        runner.withPropertyValues("quick.start.boot.idempotent.enabled=true")
            .withBean("requestIdentity", RequestIdentity.class, () -> new RequestIdentity(request))
            .withBean(ContextService.class)
            .withBean(IdempotentOperations.class, () -> new IdempotentOperations() {
                @Override
                public <T> T execute(IdempotentRequest rule, IdempotentAction<T> action) throws Throwable {
                    assertThat(rule.key()).isEqualTo(request.getHeader("X-Request-Id"));
                    return action.execute();
                }
            })
            .run(context -> {
                request.addHeader("X-Request-Id", "request-1");
                assertThat(context.getBean(ContextService.class).call()).isEqualTo("ok");
                request.removeHeader("X-Request-Id");
                assertThatThrownBy(() -> context.getBean(ContextService.class).call())
                    .isInstanceOf(IllegalArgumentException.class);
            });
    }

    public static class RequestIdentity {

        private final jakarta.servlet.http.HttpServletRequest request;

        RequestIdentity(jakarta.servlet.http.HttpServletRequest request) {
            this.request = request;
        }

        public String requestId() {
            return request.getHeader("X-Request-Id");
        }

    }

    static class ContextService {

        @Idempotent(resource = "context", key = "@requestIdentity.requestId()")
        public String call() {
            return "ok";
        }

    }

}
