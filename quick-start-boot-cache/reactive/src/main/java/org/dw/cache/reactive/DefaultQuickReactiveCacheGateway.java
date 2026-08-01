package org.dw.cache.reactive;

import java.time.Duration;
import java.util.function.Predicate;

import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheChangeSignalHub;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;

/**
 * 全链路延迟执行的响应式缓存网关。
 */
public final class DefaultQuickReactiveCacheGateway implements QuickReactiveCacheGateway {

    private final CacheStore localStore;

    private final ReactiveCacheStore remoteStore;

    private final ReactiveCacheLeaseService leaseService;

    private final CacheInvalidationBus invalidationBus;

    private final CachePolicyResolver policyResolver;

    private final ReactiveSingleFlight singleFlight;

    private final String instanceId;

    private final ReactiveRefreshCoordinator refreshCoordinator;

    private final CacheChangeSignalHub changeSignals;

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId) {
        this(localStore, remoteStore, leaseService, invalidationBus, policyResolver, singleFlight, instanceId, null,
                null);
    }

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId,
            ReactiveRefreshCoordinator refreshCoordinator) {
        this(localStore, remoteStore, leaseService, invalidationBus, policyResolver, singleFlight, instanceId,
                refreshCoordinator, null);
    }

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId,
            ReactiveRefreshCoordinator refreshCoordinator, CacheChangeSignalHub changeSignals) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStore = remoteStore == null ? new NoopReactiveCacheStore() : remoteStore;
        this.leaseService = leaseService == null ? new NoopReactiveCacheLeaseService() : leaseService;
        this.invalidationBus = invalidationBus == null ? new NoopCacheInvalidationBus() : invalidationBus;
        this.policyResolver = policyResolver;
        this.singleFlight = singleFlight;
        this.instanceId = instanceId;
        this.refreshCoordinator = refreshCoordinator;
        this.changeSignals = changeSignals;
    }

    @Override
    public <T> Mono<T> get(QuickCacheGetRequest<T> request) {
        return Mono.defer(() -> read(request, policyResolver.resolve(request.policyName())))
            .flatMap(result -> result.hit() ? valueMono(result.entry()) : Mono.empty());
    }

    @Override
    public <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader) {
        return getOrLoad(request, loader, value -> true);
    }

    <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            Predicate<T> cacheDecision) {
        return getOrLoad(request, loader, loader, cacheDecision);
    }

    <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            ReactiveCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            QuickCacheGetRequest<T> getRequest = new QuickCacheGetRequest<>(request.cacheKey(), request.policyName(),
                    request.valueType());
            Mono<ValueSignal<T>> signal = read(getRequest, policy).flatMap(result -> {
                if (result.hit()) {
                    if (result.entry().isLogicalExpired(System.currentTimeMillis()) && refreshCoordinator != null) {
                        refreshCoordinator.submit(request.cacheKey().toStorageKey(), policy.getRefreshCooldown(),
                                refresh(request, refreshLoader, cacheDecision, policy));
                    }
                    return Mono.just(ValueSignal.<T>fromEntry(result.entry()));
                }
                return singleFlight.<ValueSignal<T>>execute(request.cacheKey().toStorageKey(),
                        () -> acquireAndLoad(request, getRequest, loader, policy, cacheDecision,
                                System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos()));
            });
            return signal.flatMap(ValueSignal::toMono);
        });
    }

    private <T> Mono<Void> refresh(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            Predicate<T> cacheDecision, CachePolicyDefinition policy) {
        return singleFlight
            .execute(request.cacheKey().toStorageKey(), () -> withLease(request.cacheKey().toLeaseKey(), policy, loader
                .load()
                .map(ValueSignal::value)
                .switchIfEmpty(Mono.just(ValueSignal.empty()))
                .timeout(policy.getLoadTimeout())
                .flatMap(signal -> cacheDecision.test(signal.value()) ? mutatePut(
                        new QuickCachePutRequest<>(request.cacheKey(), request.policyName(), signal.value()), policy)
                        : Mono.empty())));
    }

    @Override
    public <T> Mono<Void> put(QuickCachePutRequest<T> request) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            return withLease(request.cacheKey().toLeaseKey(), policy, mutatePut(request, policy));
        });
    }

    @Override
    public Mono<Void> evict(QuickCacheEvictRequest request) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            return withLease(request.cacheKey().toLeaseKey(), policy, mutateEvict(request, policy));
        });
    }

    private <T> Mono<ValueSignal<T>> acquireAndLoad(QuickCacheLoadRequest<T> request,
            QuickCacheGetRequest<T> getRequest, ReactiveCacheValueLoader<T> loader, CachePolicyDefinition policy,
            Predicate<T> cacheDecision, long deadline) {
        if (System.nanoTime() >= deadline) {
            return Mono.error(new CacheLockException("等待缓存租约超时", null, java.util.Map.of("cacheName",
                    request.cacheKey().cacheName(), "entryKey", request.cacheKey().entryKey())));
        }
        Mono<ValueSignal<T>> leader = Mono
            .usingWhen(leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime()),
                    lease -> withRenewal(
                            read(getRequest,
                                    policy)
                                .flatMap(
                                        result -> result
                                            .hit() ? Mono.just(ValueSignal.fromEntry(result.entry()))
                                                    : loader.load()
                                                        .map(ValueSignal::value)
                                                        .switchIfEmpty(Mono.just(ValueSignal.empty()))
                                                        .timeout(policy.getLoadTimeout())
                                                        .flatMap(signal -> cacheDecision.test(signal.value())
                                                                ? mutatePut(
                                                                        new QuickCachePutRequest<>(request.cacheKey(),
                                                                                request.policyName(), signal.value()),
                                                                        policy)
                                                                    .thenReturn(signal)
                                                                : Mono.just(signal))),
                            lease, policy),
                    ReactiveCacheLease::release, (lease, failure) -> lease.release(), ReactiveCacheLease::release);
        Mono<ValueSignal<T>> follower = waitForChange(request.cacheKey().toStorageKey()).then(read(getRequest, policy))
            .flatMap(result -> result.hit() ? Mono.just(ValueSignal.fromEntry(result.entry()))
                    : acquireAndLoad(request, getRequest, loader, policy, cacheDecision, deadline));
        return leader.switchIfEmpty(follower);
    }

    private Mono<Void> waitForChange(String storageKey) {
        if (changeSignals == null)
            return Mono.delay(Duration.ofMillis(50)).then();
        return Mono.firstWithSignal(Mono.defer(() -> Mono.<Void>create(sink -> {
            CacheChangeSignalHub.Registration registration = changeSignals.register(storageKey, sink::success);
            sink.onDispose(registration::close);
        })), Mono.delay(Duration.ofMillis(50)).then());
    }

    private <T> Mono<Void> mutatePut(QuickCachePutRequest<T> request, CachePolicyDefinition policy) {
        if (request.value() == null && !policy.isCacheNullValues()) {
            return mutateEvict(new QuickCacheEvictRequest(request.cacheKey(), request.policyName()), policy);
        }
        long now = System.currentTimeMillis();
        CacheEntry entry = request.value() == null ? CacheEntry.nullValue(now) : CacheEntry.of(request.value(), now);
        if (!policy.getLogicalExpireAfter().isZero()) {
            entry = entry.withLogicalExpiry(now + policy.getLogicalExpireAfter().toMillis());
        }
        CacheEntry finalEntry = entry;
        Duration ttl = request.value() == null ? policy.getNullValueTimeToLive() : policy.getTimeToLive();
        Mono<Void> remote = policy.isRemoteEnabled()
                ? remoteStore.put(request.cacheKey().toStorageKey(), finalEntry, ttl) : Mono.empty();
        return remote.then(Mono.fromRunnable(() -> {
            if (policy.isLocalEnabled())
                localStore.put(request.cacheKey().toStorageKey(), finalEntry, ttl);
            publishInvalidation(request.cacheKey().cacheName(), request.cacheKey().toStorageKey(), policy);
        }));
    }

    private Mono<Void> mutateEvict(QuickCacheEvictRequest request, CachePolicyDefinition policy) {
        Mono<Void> remote = policy.isRemoteEnabled() ? remoteStore.evict(request.cacheKey().toStorageKey())
                : Mono.empty();
        return remote.then(Mono.fromRunnable(() -> {
            if (policy.isLocalEnabled())
                localStore.evict(request.cacheKey().toStorageKey());
            publishInvalidation(request.cacheKey().cacheName(), request.cacheKey().toStorageKey(), policy);
        }));
    }

    private Mono<Void> withLease(String key, CachePolicyDefinition policy, Mono<Void> operation) {
        return Mono
            .usingWhen(
                    leaseService.tryAcquire(key, policy.getLeaseTime())
                        .switchIfEmpty(Mono
                            .error(new CacheLockException("获取缓存租约失败", null, java.util.Map.of("leaseKey", key)))),
                    lease -> withRenewal(operation, lease, policy), ReactiveCacheLease::release,
                    (lease, failure) -> lease.release(), ReactiveCacheLease::release);
    }

    private <T> Mono<T> withRenewal(Mono<T> operation, ReactiveCacheLease lease, CachePolicyDefinition policy) {
        Mono<T> leaseLost = Flux.interval(policy.getLeaseRenewInterval())
            .concatMap(ignored -> lease.renew(policy.getLeaseTime()))
            .handle((renewed, sink) -> {
                if (!renewed)
                    sink.error(new IllegalStateException("缓存租约续期失败"));
            })
            .then(Mono.never());
        return Mono.firstWithSignal(operation, leaseLost);
    }

    private <T> Mono<CacheStoreResult> read(QuickCacheGetRequest<T> request, CachePolicyDefinition policy) {
        if (policy.isLocalEnabled()) {
            CacheStoreResult local = localStore.get(request.cacheKey().toStorageKey(), request.valueType());
            if (local.hit())
                return Mono.just(local);
        }
        if (!policy.isRemoteEnabled())
            return Mono.just(CacheStoreResult.miss());
        return remoteStore.get(request.cacheKey().toStorageKey(), request.valueType()).doOnNext(remote -> {
            if (remote.hit() && policy.isLocalEnabled() && remote.remainingTtl() != null) {
                localStore.put(request.cacheKey().toStorageKey(), remote.entry(), remote.remainingTtl());
            }
        });
    }

    @SuppressWarnings("unchecked")
    private <T> T cast(CacheEntry entry) {
        return entry.isNullValue() ? null : (T) entry.getValue();
    }

    private <T> Mono<T> valueMono(CacheEntry entry) {
        T value = cast(entry);
        return value == null ? Mono.empty() : Mono.just(value);
    }

    private record ValueSignal<T>(T value) {
        static <T> ValueSignal<T> value(T value) {
            return new ValueSignal<>(value);
        }

        static <T> ValueSignal<T> empty() {
            return new ValueSignal<>(null);
        }

        @SuppressWarnings("unchecked")
        static <T> ValueSignal<T> fromEntry(CacheEntry entry) {
            return entry.isNullValue() ? empty() : value((T) entry.getValue());
        }

        Mono<T> toMono() {
            return value == null ? Mono.empty() : Mono.just(value);
        }
    }

    private void publishInvalidation(String cacheName, String storageKey, CachePolicyDefinition policy) {
        if (policy.isInvalidationEnabled() && policy.isRemoteEnabled()) {
            invalidationBus.publish(new CacheInvalidationEvent(instanceId, cacheName, storageKey));
        }
    }

}
