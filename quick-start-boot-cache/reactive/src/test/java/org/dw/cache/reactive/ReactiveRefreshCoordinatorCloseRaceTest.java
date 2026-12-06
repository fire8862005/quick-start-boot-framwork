package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

/**
 * A4 确定性并发测试：覆盖 tryOpen 窗口、subscribeWith 线性化、并发 close() 等待与中断恢复、 订阅栈重入 close() 无死锁以及
 * dispose 抛出 Error 时继续清理剩余订阅。
 */
class ReactiveRefreshCoordinatorCloseRaceTest {

    @Test
    void shouldNotSubscribeOrLeaveActiveTaskWhenClosedDuringTryOpenWindow() throws Exception {
        CountDownLatch enteredTryOpen = new CountDownLatch(1);
        CountDownLatch closeCompleted = new CountDownLatch(1);
        AtomicBoolean subscribed = new AtomicBoolean(false);

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> {
            enteredTryOpen.countDown();
            try {
                assertThat(closeCompleted.await(2, TimeUnit.SECONDS)).isTrue();
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return true;
        });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> submitted = pool
                .submit(() -> coordinator.submit("users:1", Duration.ofSeconds(10), Mono.defer(() -> {
                    subscribed.set(true);
                    return Mono.just("refreshed");
                })));

            assertThat(enteredTryOpen.await(2, TimeUnit.SECONDS)).isTrue();
            coordinator.close();
            closeCompleted.countDown();

            assertThat(submitted.get(2, TimeUnit.SECONDS)).isFalse();
            assertThat(subscribed).isFalse();
            assertThat(coordinator.activeCount()).isZero();
            assertThat(coordinator.submittedCount()).isZero();
            assertThat(coordinator.suppressedCount()).isEqualTo(1L);
        }
        finally {
            pool.shutdownNow();
        }
    }

    @Test
    void shouldLinearizeCloseWithInFlightSubscribeAndCancelBeforeCloseReturns() throws Exception {
        CountDownLatch enteredSubscribe = new CountDownLatch(1);
        CountDownLatch releaseSubscribe = new CountDownLatch(1);
        CountDownLatch closeStarted = new CountDownLatch(1);
        CountDownLatch closeFinished = new CountDownLatch(1);
        AtomicBoolean closeReturnedWhileSubscribing = new AtomicBoolean(false);
        AtomicBoolean subscriptionCancelled = new AtomicBoolean(false);
        AtomicBoolean postCloseSubscribed = new AtomicBoolean(false);
        Sinks.One<String> pendingRefresh = Sinks.one();

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> inFlightSubmit = pool
                .submit(() -> coordinator.submit("users:2", Duration.ofSeconds(10), Mono.defer(() -> {
                    enteredSubscribe.countDown();
                    try {
                        assertThat(releaseSubscribe.await(2, TimeUnit.SECONDS)).isTrue();
                    }
                    catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                    return pendingRefresh.asMono().doOnCancel(() -> subscriptionCancelled.set(true));
                })));

            assertThat(enteredSubscribe.await(2, TimeUnit.SECONDS)).isTrue();

            Thread closeThread = new Thread(() -> {
                closeStarted.countDown();
                coordinator.close();
                if (releaseSubscribe.getCount() > 0) {
                    closeReturnedWhileSubscribing.set(true);
                }
                closeFinished.countDown();
            }, "test-close-linearize");
            closeThread.start();

            assertThat(closeStarted.await(2, TimeUnit.SECONDS)).isTrue();
            awaitThreadWaiting(closeThread, Duration.ofSeconds(2));
            assertThat(closeFinished.getCount()).isEqualTo(1L);

            releaseSubscribe.countDown();
            assertThat(inFlightSubmit.get(2, TimeUnit.SECONDS)).isTrue();
            assertThat(closeFinished.await(2, TimeUnit.SECONDS)).isTrue();
            closeThread.join(2_000);

            assertThat(closeReturnedWhileSubscribing).isFalse();
            assertThat(subscriptionCancelled).isTrue();
            assertThat(coordinator.activeCount()).isZero();

            boolean afterClose = coordinator.submit("users:3", Duration.ofSeconds(10), Mono.defer(() -> {
                postCloseSubscribed.set(true);
                return Mono.just("never");
            }));
            assertThat(afterClose).isFalse();
            assertThat(postCloseSubscribed).isFalse();
            assertThat(coordinator.activeCount()).isZero();
        }
        finally {
            pool.shutdownNow();
        }
    }

    @Test
    void shouldWaitForFirstCloserDisposalBeforeReturningFromConcurrentSecondClose() throws Exception {
        CountDownLatch enteredCancel = new CountDownLatch(1);
        CountDownLatch releaseCancel = new CountDownLatch(1);
        CountDownLatch secondCloseStarted = new CountDownLatch(1);
        CountDownLatch secondCloseFinished = new CountDownLatch(1);
        AtomicBoolean cancelCompleted = new AtomicBoolean(false);
        AtomicBoolean secondCloseSawIncompleteCancel = new AtomicBoolean(false);
        Sinks.One<String> pendingRefresh = Sinks.one();

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(coordinator.submit("users:4", Duration.ofSeconds(10), pendingRefresh.asMono().doOnCancel(() -> {
            // 同线程在 doOnCancel 内重入 close() 必须安全返回不自锁
            coordinator.close();
            enteredCancel.countDown();
            try {
                assertThat(releaseCancel.await(2, TimeUnit.SECONDS)).isTrue();
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            cancelCompleted.set(true);
        }))).isTrue();

        Thread firstCloser = new Thread(coordinator::close, "test-first-closer");
        firstCloser.start();
        assertThat(enteredCancel.await(2, TimeUnit.SECONDS)).isTrue();

        Thread secondCloser = new Thread(() -> {
            secondCloseStarted.countDown();
            coordinator.close();
            if (!cancelCompleted.get()) {
                secondCloseSawIncompleteCancel.set(true);
            }
            secondCloseFinished.countDown();
        }, "test-second-closer");
        secondCloser.start();

        assertThat(secondCloseStarted.await(2, TimeUnit.SECONDS)).isTrue();
        awaitThreadWaiting(secondCloser, Duration.ofSeconds(2));
        assertThat(secondCloseFinished.getCount()).isEqualTo(1L);
        assertThat(cancelCompleted).isFalse();

        releaseCancel.countDown();
        firstCloser.join(2_000);
        secondCloser.join(2_000);

        assertThat(secondCloseFinished.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(cancelCompleted).isTrue();
        assertThat(secondCloseSawIncompleteCancel).isFalse();
        assertThat(coordinator.activeCount()).isZero();
    }

    @Test
    void shouldNotDeadlockAndShouldCancelSubscriptionWhenCloseCalledInsideSubscribeStack() {
        AtomicBoolean deferCancelled = new AtomicBoolean(false);
        AtomicBoolean doOnSubscribeCancelled = new AtomicBoolean(false);
        AtomicBoolean nestedRejected = new AtomicBoolean(false);
        Sinks.One<String> sink1 = Sinks.one();
        Sinks.One<String> sink2 = Sinks.one();

        // 场景 1：在 Mono.defer 同步调用栈内重入 close()
        ReactiveRefreshCoordinator deferCoordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(deferCoordinator.submit("users:reenter-defer", Duration.ofSeconds(10), Mono.defer(() -> {
            deferCoordinator.close();
            nestedRejected.set(!deferCoordinator.submit("users:nested", Duration.ofSeconds(10), Mono.just("x")));
            return sink1.asMono().doOnCancel(() -> deferCancelled.set(true));
        }))).isTrue();
        assertThat(deferCoordinator.isClosed()).isTrue();
        assertThat(nestedRejected).isTrue();
        assertThat(deferCancelled).isTrue();
        assertThat(deferCoordinator.activeCount()).isZero();
        // 后续再次 close() 立即可返回
        deferCoordinator.close();

        // 场景 2：在 doOnSubscribe 同步回调内重入 close()
        ReactiveRefreshCoordinator subscribeHookCoordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(subscribeHookCoordinator.submit("users:reenter-hook", Duration.ofSeconds(10),
                sink2.asMono()
                    .doOnSubscribe(subscription -> subscribeHookCoordinator.close())
                    .doOnCancel(() -> doOnSubscribeCancelled.set(true))))
            .isTrue();
        assertThat(subscribeHookCoordinator.isClosed()).isTrue();
        assertThat(doOnSubscribeCancelled).isTrue();
        assertThat(subscribeHookCoordinator.activeCount()).isZero();
    }

    @Test
    void shouldKeepWaitingUntilDisposalCompletesAndRestoreInterruptFlagWhenConcurrentCloserIsInterrupted()
            throws Exception {
        CountDownLatch enteredCancel = new CountDownLatch(1);
        CountDownLatch releaseCancel = new CountDownLatch(1);
        CountDownLatch secondCloseStarted = new CountDownLatch(1);
        CountDownLatch secondCloseFinished = new CountDownLatch(1);
        AtomicBoolean cancelCompleted = new AtomicBoolean(false);
        AtomicBoolean secondCloseSawIncompleteCancel = new AtomicBoolean(false);
        AtomicBoolean secondCloseInterruptRestored = new AtomicBoolean(false);
        Sinks.One<String> pendingRefresh = Sinks.one();

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(
                coordinator.submit("users:interrupt", Duration.ofSeconds(10), pendingRefresh.asMono().doOnCancel(() -> {
                    enteredCancel.countDown();
                    try {
                        assertThat(releaseCancel.await(2, TimeUnit.SECONDS)).isTrue();
                    }
                    catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                    cancelCompleted.set(true);
                })))
            .isTrue();

        Thread firstCloser = new Thread(coordinator::close, "test-first-closer-int");
        firstCloser.start();
        assertThat(enteredCancel.await(2, TimeUnit.SECONDS)).isTrue();

        Thread secondCloser = new Thread(() -> {
            secondCloseStarted.countDown();
            coordinator.close();
            if (!cancelCompleted.get()) {
                secondCloseSawIncompleteCancel.set(true);
            }
            secondCloseInterruptRestored.set(Thread.currentThread().isInterrupted());
            secondCloseFinished.countDown();
        }, "test-second-closer-int");
        secondCloser.start();

        assertThat(secondCloseStarted.await(2, TimeUnit.SECONDS)).isTrue();
        awaitThreadWaiting(secondCloser, Duration.ofSeconds(2));

        // 中断等待中的第二关闭者：等待其真正捕获 InterruptedException（清除中断位）并重新进入 WAITING，证明不提前返回
        secondCloser.interrupt();
        awaitInterruptHandledAndStillWaiting(secondCloser, Duration.ofSeconds(2));
        assertThat(secondCloseFinished.getCount()).isEqualTo(1L);
        assertThat(cancelCompleted).isFalse();

        releaseCancel.countDown();
        firstCloser.join(2_000);
        secondCloser.join(2_000);

        assertThat(secondCloseFinished.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(cancelCompleted).isTrue();
        assertThat(secondCloseSawIncompleteCancel).isFalse();
        assertThat(secondCloseInterruptRestored).isTrue();
        assertThat(coordinator.activeCount()).isZero();
    }

    @Test
    void shouldDisposeAllRemainingSubscribersAndPropagateErrorWhenOneDisposeThrowsError() {
        AtomicBoolean firstDisposed = new AtomicBoolean(false);
        AtomicBoolean secondDisposed = new AtomicBoolean(false);
        Mono<String> throwingCancelMono = new Mono<>() {
            @Override
            public void subscribe(reactor.core.CoreSubscriber<? super String> actual) {
                actual.onSubscribe(new org.reactivestreams.Subscription() {
                    @Override
                    public void request(long n) {
                    }

                    @Override
                    public void cancel() {
                        firstDisposed.set(true);
                        throw new AssertionError("fatal-dispose-error");
                    }
                });
            }
        };
        Sinks.One<String> sink2 = Sinks.one();

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(coordinator.submit("users:err-1", Duration.ofSeconds(10), throwingCancelMono)).isTrue();
        assertThat(coordinator.submit("users:err-2", Duration.ofSeconds(10),
                sink2.asMono().doOnCancel(() -> secondDisposed.set(true))))
            .isTrue();

        assertThatThrownBy(coordinator::close).isInstanceOf(AssertionError.class)
            .hasMessageContaining("fatal-dispose-error");
        assertThat(firstDisposed).isTrue();
        assertThat(secondDisposed).isTrue();
        assertThat(coordinator.activeCount()).isZero();
        // 后续 close() 仍可正常返回，不挂起
        coordinator.close();
    }

    @Test
    void shouldPreserveOriginalErrorWhenMultipleDisposalsThrowSameInstance() {
        AssertionError sharedFailure = new AssertionError("shared-dispose-error");
        AtomicBoolean firstDisposed = new AtomicBoolean(false);
        AtomicBoolean secondDisposed = new AtomicBoolean(false);
        Mono<String> first = throwingCancelMono(sharedFailure, firstDisposed);
        Mono<String> second = throwingCancelMono(sharedFailure, secondDisposed);

        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        assertThat(coordinator.submit("users:shared-error-1", Duration.ofSeconds(10), first)).isTrue();
        assertThat(coordinator.submit("users:shared-error-2", Duration.ofSeconds(10), second)).isTrue();

        assertThatThrownBy(coordinator::close).isSameAs(sharedFailure);
        assertThat(firstDisposed).isTrue();
        assertThat(secondDisposed).isTrue();
        assertThat(coordinator.activeCount()).isZero();
        coordinator.close();
    }

    @Test
    void shouldPreserveSubscribeErrorWhenDeferredDisposeThrowsSameInstance() {
        LinkageError sharedFailure = new LinkageError("shared-subscribe-and-dispose-error");
        AtomicBoolean disposed = new AtomicBoolean(false);
        ReactiveRefreshCoordinator coordinator = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        Mono<String> source = new Mono<>() {
            @Override
            public void subscribe(reactor.core.CoreSubscriber<? super String> actual) {
                actual.onSubscribe(new org.reactivestreams.Subscription() {
                    @Override
                    public void request(long n) {
                    }

                    @Override
                    public void cancel() {
                        disposed.set(true);
                        throw sharedFailure;
                    }
                });
                coordinator.close();
                throw sharedFailure;
            }
        };

        assertThatThrownBy(() -> coordinator.submit("users:shared-subscribe-error", Duration.ofSeconds(10), source))
            .isSameAs(sharedFailure);
        assertThat(disposed).isTrue();
        assertThat(coordinator.isClosed()).isTrue();
        assertThat(coordinator.activeCount()).isZero();
    }

    private static Mono<String> throwingCancelMono(Error failure, AtomicBoolean disposed) {
        return new Mono<>() {
            @Override
            public void subscribe(reactor.core.CoreSubscriber<? super String> actual) {
                actual.onSubscribe(new org.reactivestreams.Subscription() {
                    @Override
                    public void request(long n) {
                    }

                    @Override
                    public void cancel() {
                        disposed.set(true);
                        throw failure;
                    }
                });
            }
        };
    }

    private static void awaitThreadWaiting(Thread thread, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            Thread.State state = thread.getState();
            if (state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("期望线程进入 WAITING 状态，但超时时状态为: " + thread.getState());
    }

    private static void awaitInterruptHandledAndStillWaiting(Thread thread, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            Thread.State state = thread.getState();
            if (!thread.isInterrupted() && (state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING)) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError(
                "期望线程处理中断后继续保持 WAITING，但超时时 state=" + thread.getState() + ", interrupted=" + thread.isInterrupted());
    }

}
