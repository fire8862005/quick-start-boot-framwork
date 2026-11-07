package org.dw.idempotent;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IdempotentTransactionTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    private final IdempotentOperations operations = new RedisIdempotentOperations(redis, "test:");

    private final IdempotentRequest request = new IdempotentRequest("orders", "one", Duration.ofSeconds(30),
            Duration.ofHours(24));

    private final TestTransactionManager manager = new TestTransactionManager();

    private final TransactionTemplate transaction = new TransactionTemplate(manager);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void allowAcquisitionAndCompletion() {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(1L);
    }

    @Test
    void successfulActionIsConfirmedOnlyAfterOuterCommit() {
        String response = transaction.execute(status -> {
            String result = execute(() -> "ok");
            assertThat(result).isEqualTo("ok");
            verifyNoFinalization();
            assertThat(manager.commits).hasValue(0);
            return "response";
        });
        assertThat(response).isEqualTo("response");
        assertThat(manager.commits).hasValue(1);
        verify(redis).execute(any(RedisScript.class), anyList(), anyString(), eq("86400000"));
    }

    @Test
    void outerRollbackReleasesInsteadOfCompletingTheLease() {
        transaction.executeWithoutResult(status -> {
            execute(() -> "ok");
            verifyNoFinalization();
            status.setRollbackOnly();
        });
        assertThat(manager.rollbacks).hasValue(1);
        verify(redis).execute(any(RedisScript.class), anyList(), anyString());
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString(), anyString());
    }

    @Test
    void caughtBusinessFailureKeepsLeaseUntilOuterTransactionEnds() {
        var failure = new IllegalArgumentException("business failure");
        transaction.executeWithoutResult(status -> {
            assertThatThrownBy(() -> execute(() -> {
                throw failure;
            })).isSameAs(failure);
            verifyNoFinalization();
            status.setRollbackOnly();
        });
        verify(redis).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    void caughtFailureFollowedByCommitStillProtectsCommittedSideEffects() {
        transaction.executeWithoutResult(status -> {
            assertThatThrownBy(() -> execute(() -> {
                throw new IllegalArgumentException("caught by caller");
            })).hasMessage("caught by caller");
            verifyNoFinalization();
        });
        verify(redis).execute(any(RedisScript.class), anyList(), anyString(), eq("86400000"));
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisCompletionFailureIsPropagatedAfterCommitWithoutReleasingLease() {
        var failure = new IllegalStateException("Redis unavailable after commit");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenAnswer(invocation -> {
            assertThat(manager.commits).hasValue(1);
            throw failure;
        });
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> execute(() -> "ok"))).isSameAs(failure);
        assertThat(manager.commits).hasValue(1);
        assertThat(manager.rollbacks).hasValue(0);
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    void unknownCommitOutcomeKeepsLeaseWithoutMarkingSuccessOrReleasingIt() {
        manager.failCommit = true;
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> execute(() -> "ok")))
            .isInstanceOf(TransactionSystemException.class);
        verifyNoFinalization();
    }

    @Test
    @SuppressWarnings("unchecked")
    void leaseLossAfterCommitIsReportedWithoutReleasingAnotherOwnersRecord() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(0L);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> execute(() -> "ok")))
            .isInstanceOf(IdempotentLeaseLostException.class);
        assertThat(manager.commits).hasValue(1);
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    void transactionWithoutSynchronizationIsRejectedBeforeBusinessOrRedisAccess() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> execute(() -> {
                throw new AssertionError("Business must not execute");
            })).isInstanceOf(IllegalStateException.class).hasMessageContaining("synchronization");
        }
        finally {
            TransactionSynchronizationManager.clear();
        }
        verify(redis, never()).opsForValue();
    }

    @Test
    void asynchronousMisuseRetainsLeaseEvenWhenOuterTransactionRollsBack() {
        transaction.executeWithoutResult(status -> {
            assertThatThrownBy(() -> execute(CompletableFuture::new)).isInstanceOf(IllegalArgumentException.class);
            status.setRollbackOnly();
        });
        verifyNoFinalization();
    }

    private void verifyNoFinalization() {
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    private <T> T execute(IdempotentAction<T> action) {
        try {
            return operations.execute(request, action);
        }
        catch (RuntimeException | Error failure) {
            throw failure;
        }
        catch (Throwable failure) {
            throw new AssertionError(failure);
        }
    }

    static class TestTransactionManager extends AbstractPlatformTransactionManager {

        final AtomicInteger commits = new AtomicInteger();

        final AtomicInteger rollbacks = new AtomicInteger();

        boolean failCommit;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            if (failCommit) {
                throw new TransactionSystemException("Commit outcome unknown");
            }
            commits.incrementAndGet();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbacks.incrementAndGet();
        }

    }

}
