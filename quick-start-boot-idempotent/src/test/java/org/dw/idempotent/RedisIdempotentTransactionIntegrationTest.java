package org.dw.idempotent;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.support.TransactionTemplate;
import quick.start.boot.core.aop.MethodKeySupport;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named = "quick.redis.test.port", matches = "\\d+")
class RedisIdempotentTransactionIntegrationTest {

    private final IdempotentRequest request = new IdempotentRequest("orders", "one", Duration.ofSeconds(5),
            Duration.ofSeconds(30));

    private final String prefix = "test:" + UUID.randomUUID() + ":";

    private final IdempotentTransactionTest.TestTransactionManager manager = new IdempotentTransactionTest.TestTransactionManager();

    private final TransactionTemplate transaction = new TransactionTemplate(manager);

    private LettuceConnectionFactory factory;

    private StringRedisTemplate redis;

    private IdempotentOperations operations;

    @BeforeEach
    void connectToRedis() {
        factory = new LettuceConnectionFactory("localhost", Integer.getInteger("quick.redis.test.port"));
        factory.afterPropertiesSet();
        factory.start();
        redis = new StringRedisTemplate(factory);
        operations = new RedisIdempotentOperations(redis, prefix);
    }

    @AfterEach
    void disconnectFromRedis() {
        factory.destroy();
    }

    @Test
    void commitStartsRetentionOnlyAfterTheOuterTransactionCompletes() {
        transaction.executeWithoutResult(status -> {
            assertThatCode(() -> operations.execute(request, () -> "ok")).doesNotThrowAnyException();
            assertDuplicate();
            assertThat(redis.getExpire(prefix + MethodKeySupport.digest(request.resource(), request.key()),
                    TimeUnit.MILLISECONDS))
                .isPositive()
                .isLessThanOrEqualTo(5000L);
        });
        assertDuplicate();
        assertThat(redis.getExpire(prefix + MethodKeySupport.digest(request.resource(), request.key()),
                TimeUnit.MILLISECONDS))
            .isGreaterThan(20000L);
    }

    @Test
    void rolledBackSuccessCanBeRetried() throws Throwable {
        transaction.executeWithoutResult(status -> {
            assertThatCode(() -> operations.execute(request, () -> "rolled back")).doesNotThrowAnyException();
            assertDuplicate();
            status.setRollbackOnly();
        });
        assertThat(operations.execute(request, () -> "retry")).isEqualTo("retry");
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void caughtBusinessFailureUsesTheFinalTransactionOutcome(boolean rollback) throws Throwable {
        transaction.executeWithoutResult(status -> {
            assertThatThrownBy(() -> operations.execute(request, () -> {
                throw new IllegalArgumentException("business failure");
            })).hasMessage("business failure");
            assertDuplicate();
            if (rollback) {
                status.setRollbackOnly();
            }
        });
        if (rollback) {
            assertThat(operations.execute(request, () -> "retry")).isEqualTo("retry");
        }
        else {
            assertDuplicate();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedRedisConfirmationAfterCommitKeepsTheRealLease() {
        var failingRedis = spy(redis);
        var failure = new RedisConnectionFailureException("Completion unavailable");
        doThrow(failure).when(failingRedis).execute(any(RedisScript.class), anyList(), any(Object[].class));
        var failingOperations = new RedisIdempotentOperations(failingRedis, prefix);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            assertThatCode(() -> failingOperations.execute(request, () -> "committed")).doesNotThrowAnyException();
        })).isSameAs(failure);
        assertThat(manager.commits).hasValue(1);
        assertThat(manager.rollbacks).hasValue(0);
        assertDuplicate();
    }

    private void assertDuplicate() {
        assertThatThrownBy(() -> operations.execute(request, () -> {
            throw new AssertionError("Duplicate business must not execute");
        })).isInstanceOf(DuplicateExecutionException.class);
    }

}
