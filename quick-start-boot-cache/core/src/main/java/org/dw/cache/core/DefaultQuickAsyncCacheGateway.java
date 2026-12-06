package org.dw.cache.core;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLoadTimeoutException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.gateway.AsyncCacheableExecutionSupport;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.AsyncCacheLease;
import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.dw.cache.api.port.AsyncCacheValueLoader;
import org.dw.cache.core.support.NoopAsyncCacheLeaseService;

/**
 * 基于原生 CompletionStage 的异步缓存网关。
 */
public final class DefaultQuickAsyncCacheGateway implements AsyncCacheableExecutionSupport {

    private final AsyncCacheReadCoordinator readCoordinator;

    private final AsyncCacheMutationCoordinator mutationCoordinator;

    private final CachePolicyResolver policyResolver;

    private final AsyncSingleFlight singleFlight;

    private final AsyncCacheLeaseService leaseService;

    private final ScheduledExecutorService scheduler;

    private final CacheRefreshCoordinator refreshCoordinator;

    private final CacheChangeSignalHub changeSignals;

    public DefaultQuickAsyncCacheGateway(AsyncCacheReadCoordinator readCoordinator,
            AsyncCacheMutationCoordinator mutationCoordinator, CachePolicyResolver policyResolver,
            AsyncSingleFlight singleFlight, AsyncCacheLeaseService leaseService, ScheduledExecutorService scheduler) {
        this(readCoordinator, mutationCoordinator, policyResolver, singleFlight, leaseService, scheduler, null, null);
    }

    public DefaultQuickAsyncCacheGateway(AsyncCacheReadCoordinator readCoordinator,
            AsyncCacheMutationCoordinator mutationCoordinator, CachePolicyResolver policyResolver,
            AsyncSingleFlight singleFlight, AsyncCacheLeaseService leaseService, ScheduledExecutorService scheduler,
            CacheRefreshCoordinator refreshCoordinator) {
        this(readCoordinator, mutationCoordinator, policyResolver, singleFlight, leaseService, scheduler,
                refreshCoordinator, null);
    }

    public DefaultQuickAsyncCacheGateway(AsyncCacheReadCoordinator readCoordinator,
            AsyncCacheMutationCoordinator mutationCoordinator, CachePolicyResolver policyResolver,
            AsyncSingleFlight singleFlight, AsyncCacheLeaseService leaseService, ScheduledExecutorService scheduler,
            CacheRefreshCoordinator refreshCoordinator, CacheChangeSignalHub changeSignals) {
        this.readCoordinator = readCoordinator;
        this.mutationCoordinator = mutationCoordinator;
        this.policyResolver = policyResolver;
        this.singleFlight = singleFlight;
        this.leaseService = leaseService == null ? new NoopAsyncCacheLeaseService() : leaseService;
        this.scheduler = scheduler;
        this.refreshCoordinator = refreshCoordinator;
        this.changeSignals = changeSignals;
    }

    public boolean hasRemoteStore() {
        return readCoordinator.hasRemoteStore() && mutationCoordinator.hasRemoteStore();
    }

    public boolean hasInvalidationBus() {
        return mutationCoordinator.hasInvalidationBus();
    }

    private CacheConfigurationException checkPorts(CachePolicyDefinition policy, boolean writeOperation) {
        if (policy.isRemoteEnabled() && !hasRemoteStore()) {
            return new CacheConfigurationException("缓存策略启用了远程存储，但异步网关未装配可用的 AsyncCacheStore", null,
                    java.util.Map.of("policy", policy.getName()));
        }
        if (writeOperation && policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !hasInvalidationBus()) {
            return new CacheConfigurationException("缓存策略启用了失效广播，但异步网关未装配可用的 CacheInvalidationBus", null,
                    java.util.Map.of("policy", policy.getName()));
        }
        return null;
    }

    @Override
    public <T> CompletionStage<Optional<T>> get(QuickCacheGetRequest<T> request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        CacheConfigurationException portError = checkPorts(policy, false);
        if (portError != null) {
            return CompletableFuture.failedStage(portError);
        }
        return readCoordinator.read(request, policy)
            .thenApply(result -> result.hit() ? Optional.ofNullable(result.value()) : Optional.empty());
    }

    @Override
    public <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader) {
        return getOrLoad(request, loader, value -> true);
    }

    <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader,
            Predicate<T> cacheDecision) {
        return getOrLoad(request, loader, loader, cacheDecision);
    }

    @Override
    public <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader,
            AsyncCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        CacheConfigurationException portError = checkPorts(policy, true);
        if (portError != null) {
            return CompletableFuture.failedStage(portError);
        }
        QuickCacheGetRequest<T> getRequest = new QuickCacheGetRequest<>(request.cacheKey(), request.policyName(),
                request.valueType());
        return composeCancellable(readCoordinator.read(getRequest, policy), cached -> {
            if (cached.hit()) {
                if (cached.refreshSuggested() && refreshCoordinator != null) {
                    refreshCoordinator.submitAsync(request.cacheKey().toStorageKey(), policy.getRefreshCooldown(),
                            () -> refresh(request, refreshLoader, cacheDecision, policy));
                }
                return CompletableFuture.completedFuture(cached.value());
            }
            return singleFlight.execute(request.cacheKey().toStorageKey(), () -> acquireAndLoad(request, getRequest,
                    loader, policy, cacheDecision, System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos()));
        });
    }

    private <T> CompletionStage<Void> refresh(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader,
            Predicate<T> cacheDecision, CachePolicyDefinition policy) {
        return singleFlight.execute(request.cacheKey().toStorageKey(),
                () -> leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime())
                    .thenCompose(optional -> {
                        if (optional.isEmpty())
                            return CompletableFuture.completedFuture(null);
                        AsyncLeaseSession session = startRenewal(optional.get(), policy);
                        CompletionStage<Void> operation = withTimeout(loader.load(), policy.getLoadTimeout(),
                                request.cacheKey())
                            .thenCompose(value -> session.valid().get() && cacheDecision.test(value)
                                    ? mutationCoordinator.put(request.cacheKey(), request.policyName(), value, policy)
                                    : CompletableFuture.completedFuture(null));
                        return releaseAfter(operation, session);
                    }));
    }

    @Override
    public <T> CompletionStage<Void> put(QuickCachePutRequest<T> request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        CacheConfigurationException portError = checkPorts(policy, true);
        if (portError != null) {
            return CompletableFuture.failedStage(portError);
        }
        return withAcquiredLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy,
                () -> mutationCoordinator.put(request.cacheKey(), request.policyName(), request.value(), policy));
    }

    @Override
    public CompletionStage<Void> evict(QuickCacheEvictRequest request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        CacheConfigurationException portError = checkPorts(policy, true);
        if (portError != null) {
            return CompletableFuture.failedStage(portError);
        }
        return withAcquiredLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy,
                () -> mutationCoordinator.evict(request.cacheKey(), request.policyName(), policy));
    }

    private <T> CompletionStage<T> acquireAndLoad(QuickCacheLoadRequest<T> request, QuickCacheGetRequest<T> getRequest,
            AsyncCacheValueLoader<T> loader, CachePolicyDefinition policy, Predicate<T> cacheDecision, long deadline) {
        if (System.nanoTime() >= deadline) {
            return CompletableFuture.failedStage(new CacheLockException("等待缓存租约超时", null, java.util.Map.of("cacheName",
                    request.cacheKey().cacheName(), "entryKey", request.cacheKey().entryKey())));
        }
        return composeCancellable(leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime()),
                optionalLease -> {
                    if (optionalLease.isPresent()) {
                        AsyncLeaseSession session = startRenewal(optionalLease.get(), policy);
                        CompletionStage<T> operation = composeCancellable(readCoordinator.read(getRequest, policy),
                                retry -> {
                                    if (retry.hit()) {
                                        return CompletableFuture.completedFuture(retry.value());
                                    }
                                    return composeCancellable(
                                            withTimeout(loader.load(), policy.getLoadTimeout(), request.cacheKey()),
                                            value -> session.valid().get() && cacheDecision.test(value)
                                                    ? mutationCoordinator
                                                        .put(request.cacheKey(), request.policyName(), value, policy)
                                                        .thenApply(ignored -> value)
                                                    : CompletableFuture.completedFuture(value));
                                });
                        return releaseAfter(operation, session);
                    }
                    Duration waitSlice = computeWaitSlice(deadline);
                    CompletionStage<?> wakeup = changeSignals == null ? delay(waitSlice)
                            : changeSignals.awaitAsync(request.cacheKey().toStorageKey(), waitSlice);
                    return composeCancellable(wakeup, ignored -> readCoordinator.read(getRequest, policy))
                        .thenCompose(retry -> retry.hit() ? CompletableFuture.completedFuture(retry.value())
                                : acquireAndLoad(request, getRequest, loader, policy, cacheDecision, deadline));
                });
    }

    private <T> CompletionStage<T> withTimeout(CompletionStage<T> operation, Duration timeout, CacheKey cacheKey) {
        CompletableFuture<T> result = new CompletableFuture<>();
        AtomicBoolean timedOut = new AtomicBoolean(false);
        ScheduledFuture<?> timeoutTask = scheduler.schedule(() -> {
            if (!timedOut.compareAndSet(false, true)) {
                return;
            }
            cancelStage(operation);
            result.completeExceptionally(new CacheLoadTimeoutException("缓存回源超时", null,
                    java.util.Map.of("cacheName", cacheKey.cacheName(), "entryKey", cacheKey.entryKey())));
        }, timeout.toMillis(), TimeUnit.MILLISECONDS);
        result.whenComplete((ignored, failure) -> {
            timeoutTask.cancel(false);
            if (result.isCancelled()) {
                cancelStage(operation);
            }
        });
        operation.whenComplete((value, failure) -> {
            timeoutTask.cancel(false);
            if (timedOut.get()) {
                return;
            }
            if (failure == null) {
                result.complete(value);
            }
            else {
                result.completeExceptionally(failure);
            }
        });
        return result;
    }

    private CompletionStage<Void> withAcquiredLease(String storageKey, String leaseKey, CachePolicyDefinition policy,
            Supplier<CompletionStage<Void>> operation) {
        long deadline = System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos();
        return acquireLeaseWithRetry(storageKey, leaseKey, policy, deadline).thenCompose(lease -> {
            AsyncLeaseSession session = startRenewal(lease, policy);
            if (!session.valid().get()) {
                return releaseAfter(
                        CompletableFuture.failedStage(
                                new CacheLockException("缓存租约续期失效，变更未执行", null, java.util.Map.of("leaseKey", leaseKey))),
                        session);
            }
            return releaseAfter(operation.get(), session);
        });
    }

    private CompletionStage<AsyncCacheLease> acquireLeaseWithRetry(String storageKey, String leaseKey,
            CachePolicyDefinition policy, long deadline) {
        if (System.nanoTime() >= deadline) {
            return CompletableFuture
                .failedStage(new CacheLockException("获取缓存租约超时", null, java.util.Map.of("leaseKey", leaseKey)));
        }
        return leaseService.tryAcquire(leaseKey, policy.getLeaseTime()).thenCompose(optional -> {
            if (optional.isPresent()) {
                return CompletableFuture.completedFuture(optional.get());
            }
            Duration waitSlice = computeWaitSlice(deadline);
            if (waitSlice.isZero() || waitSlice.isNegative()) {
                return CompletableFuture
                    .failedStage(new CacheLockException("获取缓存租约超时", null, java.util.Map.of("leaseKey", leaseKey)));
            }
            CompletionStage<?> wakeup = changeSignals == null ? delay(waitSlice)
                    : changeSignals.awaitAsync(storageKey, waitSlice);
            return wakeup.thenCompose(ignored -> acquireLeaseWithRetry(storageKey, leaseKey, policy, deadline));
        });
    }

    private Duration computeWaitSlice(long deadline) {
        long remainingNanos = Math.min(TimeUnit.MILLISECONDS.toNanos(50), deadline - System.nanoTime());
        return remainingNanos <= 0 ? Duration.ZERO : Duration.ofNanos(remainingNanos);
    }

    private <T> CompletionStage<T> releaseAfter(CompletionStage<T> operation, AsyncLeaseSession session) {
        CompletableFuture<T> result = new CompletableFuture<>();
        result.whenComplete((ignored, failure) -> {
            if (result.isCancelled()) {
                cancelStage(operation);
                session.release();
            }
        });
        operation.whenComplete((value, failure) -> session.release().whenComplete((ignored, releaseFailure) -> {
            if (failure != null) {
                result.completeExceptionally(failure);
            }
            else if (releaseFailure != null) {
                result.completeExceptionally(releaseFailure);
            }
            else {
                result.complete(value);
            }
        }));
        return result;
    }

    private AsyncLeaseSession startRenewal(AsyncCacheLease lease, CachePolicyDefinition policy) {
        AtomicBoolean valid = new AtomicBoolean(true);
        ScheduledFuture<?> future = scheduler
            .scheduleAtFixedRate(() -> lease.renew(policy.getLeaseTime()).whenComplete((renewed, failure) -> {
                if (failure != null || !Boolean.TRUE.equals(renewed))
                    valid.set(false);
            }), policy.getLeaseRenewInterval().toMillis(), policy.getLeaseRenewInterval().toMillis(),
                    TimeUnit.MILLISECONDS);
        return new AsyncLeaseSession(lease, future, valid, new AtomicBoolean());
    }

    private record AsyncLeaseSession(AsyncCacheLease lease, ScheduledFuture<?> renewal, AtomicBoolean valid,
            AtomicBoolean released) {
        CompletionStage<Void> release() {
            if (!released.compareAndSet(false, true)) {
                return CompletableFuture.completedFuture(null);
            }
            renewal.cancel(false);
            return lease.release();
        }
    }

    private static <A, B> CompletableFuture<B> composeCancellable(CompletionStage<A> first,
            Function<A, CompletionStage<B>> mapper) {
        CompletableFuture<B> result = new CompletableFuture<>();
        AtomicReference<CompletionStage<?>> current = new AtomicReference<>(first);
        result.whenComplete((ignored, err) -> {
            if (result.isCancelled()) {
                cancelStage(current.get());
            }
        });
        first.whenComplete((value, failure) -> {
            if (result.isDone()) {
                return;
            }
            if (failure != null) {
                result.completeExceptionally(failure);
                return;
            }
            try {
                CompletionStage<B> next = mapper.apply(value);
                current.set(next);
                if (result.isCancelled()) {
                    cancelStage(next);
                    return;
                }
                next.whenComplete((nextValue, nextFailure) -> {
                    if (nextFailure != null) {
                        result.completeExceptionally(nextFailure);
                    }
                    else {
                        result.complete(nextValue);
                    }
                });
            }
            catch (Throwable error) {
                result.completeExceptionally(error);
            }
        });
        return result;
    }

    private static void cancelStage(CompletionStage<?> stage) {
        if (stage instanceof Future<?> future) {
            future.cancel(true);
        }
    }

    private CompletionStage<Void> delay(Duration duration) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        scheduler.schedule(() -> future.complete(null), duration.toMillis(), TimeUnit.MILLISECONDS);
        return future;
    }

}
