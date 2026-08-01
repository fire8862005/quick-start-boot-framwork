package org.dw.cache.core;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.function.Predicate;

import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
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
public final class DefaultQuickAsyncCacheGateway implements QuickAsyncCacheGateway {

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

    @Override
    public <T> CompletionStage<Optional<T>> get(QuickCacheGetRequest<T> request) {
        return readCoordinator.read(request, policyResolver.resolve(request.policyName()))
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

    <T> CompletionStage<T> getOrLoad(QuickCacheLoadRequest<T> request, AsyncCacheValueLoader<T> loader,
            AsyncCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        QuickCacheGetRequest<T> getRequest = new QuickCacheGetRequest<>(request.cacheKey(), request.policyName(),
                request.valueType());
        return readCoordinator.read(getRequest, policy).thenCompose(cached -> {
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
                        CompletionStage<Void> operation = withTimeout(loader.load(), policy.getLoadTimeout())
                            .thenCompose(value -> session.valid().get() && cacheDecision.test(value)
                                    ? mutationCoordinator.put(request.cacheKey(), value, policy)
                                    : CompletableFuture.completedFuture(null));
                        return releaseAfter(operation, session);
                    }));
    }

    @Override
    public <T> CompletionStage<Void> put(QuickCachePutRequest<T> request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        return withAcquiredLease(request.cacheKey().toLeaseKey(), policy,
                () -> mutationCoordinator.put(request.cacheKey(), request.value(), policy));
    }

    @Override
    public CompletionStage<Void> evict(QuickCacheEvictRequest request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        return withAcquiredLease(request.cacheKey().toLeaseKey(), policy,
                () -> mutationCoordinator.evict(request.cacheKey(), policy));
    }

    private <T> CompletionStage<T> acquireAndLoad(QuickCacheLoadRequest<T> request, QuickCacheGetRequest<T> getRequest,
            AsyncCacheValueLoader<T> loader, CachePolicyDefinition policy, Predicate<T> cacheDecision, long deadline) {
        if (System.nanoTime() >= deadline) {
            return CompletableFuture.failedStage(new CacheLockException("等待缓存租约超时", null, java.util.Map.of("cacheName",
                    request.cacheKey().cacheName(), "entryKey", request.cacheKey().entryKey())));
        }
        return leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime())
            .thenCompose(optionalLease -> {
                if (optionalLease.isPresent()) {
                    AsyncLeaseSession session = startRenewal(optionalLease.get(), policy);
                    CompletionStage<T> operation = readCoordinator.read(getRequest, policy).thenCompose(retry -> {
                        if (retry.hit())
                            return CompletableFuture.completedFuture(retry.value());
                        return withTimeout(loader.load(), policy.getLoadTimeout())
                            .thenCompose(
                                    value -> session.valid().get() && cacheDecision.test(value)
                                            ? mutationCoordinator.put(request.cacheKey(), value, policy)
                                                .thenApply(ignored -> value)
                                            : CompletableFuture.completedFuture(value));
                    });
                    return releaseAfter(operation, session);
                }
                CompletionStage<?> wakeup = changeSignals == null ? delay(Duration.ofMillis(50))
                        : changeSignals.awaitAsync(request.cacheKey().toStorageKey(), Duration.ofMillis(50));
                return wakeup.thenCompose(ignored -> readCoordinator.read(getRequest, policy))
                    .thenCompose(retry -> retry.hit() ? CompletableFuture.completedFuture(retry.value())
                            : acquireAndLoad(request, getRequest, loader, policy, cacheDecision, deadline));
            });
    }

    private <T> CompletionStage<T> withTimeout(CompletionStage<T> operation, Duration timeout) {
        CompletableFuture<T> result = new CompletableFuture<>();
        ScheduledFuture<?> timeoutTask = scheduler.schedule(
                () -> result.completeExceptionally(new java.util.concurrent.TimeoutException("缓存回源超时")),
                timeout.toMillis(), TimeUnit.MILLISECONDS);
        operation.whenComplete((value, failure) -> {
            timeoutTask.cancel(false);
            if (failure == null)
                result.complete(value);
            else
                result.completeExceptionally(failure);
        });
        return result;
    }

    private CompletionStage<Void> withAcquiredLease(String leaseKey, CachePolicyDefinition policy,
            Supplier<CompletionStage<Void>> operation) {
        return leaseService.tryAcquire(leaseKey, policy.getLeaseTime()).thenCompose(optional -> {
            if (optional.isEmpty()) {
                return CompletableFuture
                    .failedStage(new CacheLockException("获取缓存租约失败", null, java.util.Map.of("leaseKey", leaseKey)));
            }
            return releaseAfter(operation.get(), startRenewal(optional.get(), policy));
        });
    }

    private <T> CompletionStage<T> releaseAfter(CompletionStage<T> operation, AsyncLeaseSession session) {
        CompletableFuture<T> result = new CompletableFuture<>();
        operation.whenComplete((value, failure) -> session.release().whenComplete((ignored, releaseFailure) -> {
            if (failure != null)
                result.completeExceptionally(failure);
            else if (releaseFailure != null)
                result.completeExceptionally(releaseFailure);
            else
                result.complete(value);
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
        return new AsyncLeaseSession(lease, future, valid);
    }

    private record AsyncLeaseSession(AsyncCacheLease lease, ScheduledFuture<?> renewal, AtomicBoolean valid) {
        CompletionStage<Void> release() {
            renewal.cancel(false);
            return lease.release();
        }
    }

    private CompletionStage<Void> delay(Duration duration) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        scheduler.schedule(() -> future.complete(null), duration.toMillis(), TimeUnit.MILLISECONDS);
        return future;
    }

}
