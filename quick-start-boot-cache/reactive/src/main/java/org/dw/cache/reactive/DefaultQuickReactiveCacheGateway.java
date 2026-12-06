package org.dw.cache.reactive;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLoadTimeoutException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.CacheChangeSignalHub;
import org.dw.cache.core.CacheEntryFactory;
import org.dw.cache.core.CacheEventStages;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CacheMutationObserver;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheTtlResolver;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;
import org.springframework.lang.Nullable;

import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

/**
 * 全链路延迟执行的响应式缓存网关。
 */
public final class DefaultQuickReactiveCacheGateway implements ReactiveCacheableExecutionSupport {

    private final CacheStore localStore;

    private final ReactiveCacheStore remoteStore;

    private final ReactiveCacheLeaseService leaseService;

    private final CacheInvalidationBus invalidationBus;

    private final ReactiveCacheInvalidationBus reactiveInvalidationBus;

    private final boolean remoteStoreAvailable;

    private final boolean invalidationBusAvailable;

    private final CachePolicyResolver policyResolver;

    private final ReactiveSingleFlight singleFlight;

    private final String instanceId;

    private final ReactiveRefreshCoordinator refreshCoordinator;

    private final CacheChangeSignalHub changeSignals;

    private final CacheMutationObserver mutationObserver;

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId) {
        this(localStore, remoteStore, leaseService, invalidationBus, policyResolver, singleFlight, instanceId, null,
                null, null, null, null);
    }

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId,
            ReactiveRefreshCoordinator refreshCoordinator) {
        this(localStore, remoteStore, leaseService, invalidationBus, policyResolver, singleFlight, instanceId,
                refreshCoordinator, null, null, null, null);
    }

    public DefaultQuickReactiveCacheGateway(CacheStore localStore, ReactiveCacheStore remoteStore,
            ReactiveCacheLeaseService leaseService, CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId,
            ReactiveRefreshCoordinator refreshCoordinator, CacheChangeSignalHub changeSignals) {
        this(localStore, remoteStore, leaseService, invalidationBus, policyResolver, singleFlight, instanceId,
                refreshCoordinator, changeSignals, null, null, null);
    }

    public DefaultQuickReactiveCacheGateway(@Nullable CacheStore localStore, @Nullable ReactiveCacheStore remoteStore,
            @Nullable ReactiveCacheLeaseService leaseService, @Nullable CacheInvalidationBus invalidationBus,
            CachePolicyResolver policyResolver, ReactiveSingleFlight singleFlight, String instanceId,
            @Nullable ReactiveRefreshCoordinator refreshCoordinator, @Nullable CacheChangeSignalHub changeSignals,
            @Nullable CacheFailureHandler failureHandler, @Nullable QuickCacheEventPublisher eventPublisher,
            @Nullable CacheFailureTranslator failureTranslator) {
        this(localStore, remoteStore, leaseService, invalidationBus, null, policyResolver, singleFlight, instanceId,
                refreshCoordinator, changeSignals, failureHandler, eventPublisher, failureTranslator);
    }

    public DefaultQuickReactiveCacheGateway(@Nullable CacheStore localStore, @Nullable ReactiveCacheStore remoteStore,
            @Nullable ReactiveCacheLeaseService leaseService, @Nullable CacheInvalidationBus invalidationBus,
            @Nullable ReactiveCacheInvalidationBus reactiveInvalidationBus, CachePolicyResolver policyResolver,
            ReactiveSingleFlight singleFlight, String instanceId,
            @Nullable ReactiveRefreshCoordinator refreshCoordinator, @Nullable CacheChangeSignalHub changeSignals,
            @Nullable CacheFailureHandler failureHandler, @Nullable QuickCacheEventPublisher eventPublisher,
            @Nullable CacheFailureTranslator failureTranslator) {
        this.localStore = localStore == null ? new NoopCacheStore("none-local") : localStore;
        this.remoteStoreAvailable = remoteStore != null && !(remoteStore instanceof NoopReactiveCacheStore);
        this.remoteStore = remoteStore == null ? new NoopReactiveCacheStore() : remoteStore;
        this.leaseService = leaseService == null ? new NoopReactiveCacheLeaseService() : leaseService;
        this.reactiveInvalidationBus = reactiveInvalidationBus;
        this.invalidationBusAvailable = reactiveInvalidationBus != null
                || (invalidationBus != null && !(invalidationBus instanceof NoopCacheInvalidationBus));
        this.invalidationBus = invalidationBus == null ? new NoopCacheInvalidationBus() : invalidationBus;
        this.policyResolver = policyResolver;
        this.singleFlight = singleFlight;
        this.instanceId = instanceId;
        this.refreshCoordinator = refreshCoordinator;
        this.changeSignals = changeSignals;
        this.mutationObserver = new CacheMutationObserver(failureHandler, eventPublisher, failureTranslator);
    }

    public boolean hasRemoteStore() {
        return remoteStoreAvailable;
    }

    public boolean hasInvalidationBus() {
        return invalidationBusAvailable;
    }

    private CacheConfigurationException checkPorts(CachePolicyDefinition policy, boolean writeOperation) {
        if (policy.isRemoteEnabled() && !hasRemoteStore()) {
            return new CacheConfigurationException("缓存策略启用了远程存储，但响应式网关未装配可用的 ReactiveCacheStore", null,
                    java.util.Map.of("policy", policy.getName()));
        }
        if (writeOperation && policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !hasInvalidationBus()) {
            return new CacheConfigurationException("缓存策略启用了失效广播，但响应式网关未装配可用的 CacheInvalidationBus", null,
                    java.util.Map.of("policy", policy.getName()));
        }
        return null;
    }

    @Override
    public <T> Mono<T> get(QuickCacheGetRequest<T> request) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            CacheConfigurationException portError = checkPorts(policy, false);
            if (portError != null) {
                return Mono.error(portError);
            }
            return read(request, policy).flatMap(result -> result.hit() ? valueMono(result.entry()) : Mono.empty());
        });
    }

    @Override
    public <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader) {
        return getOrLoad(request, loader, value -> true);
    }

    <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            Predicate<T> cacheDecision) {
        return getOrLoad(request, loader, loader, cacheDecision);
    }

    @Override
    public <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
            ReactiveCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            CacheConfigurationException portError = checkPorts(policy, true);
            if (portError != null) {
                return Mono.error(portError);
            }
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
        return singleFlight.execute(request.cacheKey().toStorageKey(), () -> Mono.usingWhen(
                leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime())
                    .map(lease -> startRenewal(lease, policy)),
                session -> withLoadTimeout(loader.load(), policy.getLoadTimeout(), request.cacheKey())
                    .map(ValueSignal::value)
                    .switchIfEmpty(Mono.just(ValueSignal.empty()))
                    .flatMap(signal -> session.isValid() && cacheDecision.test(signal.value()) ? mutatePut(
                            new QuickCachePutRequest<>(request.cacheKey(), request.policyName(), signal.value()),
                            policy) : Mono.empty()),
                ReactiveLeaseSession::close, (session, failure) -> session.close(), ReactiveLeaseSession::close));
    }

    @Override
    public <T> Mono<Void> put(QuickCachePutRequest<T> request) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            CacheConfigurationException portError = checkPorts(policy, true);
            if (portError != null) {
                return Mono.error(portError);
            }
            return withExplicitLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy,
                    mutatePut(request, policy));
        });
    }

    @Override
    public Mono<Void> evict(QuickCacheEvictRequest request) {
        return Mono.defer(() -> {
            CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
            CacheConfigurationException portError = checkPorts(policy, true);
            if (portError != null) {
                return Mono.error(portError);
            }
            return withExplicitLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy,
                    mutateEvict(request, policy));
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
            .usingWhen(
                    leaseService.tryAcquire(request.cacheKey().toLeaseKey(), policy.getLeaseTime())
                        .map(lease -> startRenewal(lease, policy)),
                    session -> read(getRequest, policy)
                        .flatMap(result -> result.hit() ? Mono.just(ValueSignal.fromEntry(result.entry()))
                                : withLoadTimeout(loader.load(), policy.getLoadTimeout(), request.cacheKey())
                                    .map(ValueSignal::value)
                                    .switchIfEmpty(Mono.just(ValueSignal.empty()))
                                    .flatMap(signal -> session.isValid() && cacheDecision.test(signal.value())
                                            ? mutatePut(new QuickCachePutRequest<>(request.cacheKey(),
                                                    request.policyName(), signal.value()), policy)
                                                .thenReturn(signal)
                                            : Mono.just(signal))),
                    ReactiveLeaseSession::close, (session, failure) -> session.close(), ReactiveLeaseSession::close);
        Mono<ValueSignal<T>> follower = Mono.defer(() -> {
            Duration waitSlice = computeWaitSlice(deadline);
            if (waitSlice.isZero() || waitSlice.isNegative()) {
                return Mono.error(new CacheLockException("等待缓存租约超时", null, java.util.Map.of("cacheName",
                        request.cacheKey().cacheName(), "entryKey", request.cacheKey().entryKey())));
            }
            return waitForChange(request.cacheKey().toStorageKey(), waitSlice).then(read(getRequest, policy))
                .flatMap(result -> result.hit() ? Mono.just(ValueSignal.fromEntry(result.entry()))
                        : acquireAndLoad(request, getRequest, loader, policy, cacheDecision, deadline));
        });
        return leader.switchIfEmpty(follower);
    }

    private Mono<Void> waitForChange(String storageKey, Duration waitSlice) {
        if (changeSignals == null) {
            return Mono.delay(waitSlice).then();
        }
        return Mono.firstWithSignal(Mono.defer(() -> Mono.<Void>create(sink -> {
            CacheChangeSignalHub.Registration registration = changeSignals.register(storageKey, sink::success);
            sink.onDispose(registration::close);
        })), Mono.delay(waitSlice).then());
    }

    private Duration computeWaitSlice(long deadline) {
        long remainingNanos = Math.min(TimeUnit.MILLISECONDS.toNanos(50), deadline - System.nanoTime());
        return remainingNanos <= 0 ? Duration.ZERO : Duration.ofNanos(remainingNanos);
    }

    private <T> Mono<T> withLoadTimeout(Mono<T> source, Duration timeout, CacheKey cacheKey) {
        return source.timeout(timeout)
            .onErrorMap(TimeoutException.class, exception -> new CacheLoadTimeoutException("缓存回源超时", exception,
                    java.util.Map.of("cacheName", cacheKey.cacheName(), "entryKey", cacheKey.entryKey())));
    }

    private <T> Mono<Void> mutatePut(QuickCachePutRequest<T> request, CachePolicyDefinition policy) {
        if (request.value() == null && !policy.isCacheNullValues()) {
            return mutateEvict(new QuickCacheEvictRequest(request.cacheKey(), request.policyName()), policy);
        }
        return Mono.defer(() -> {
            CacheEntry finalEntry = CacheEntryFactory.create(request.value(), policy, System.currentTimeMillis());
            Duration ttl = CacheTtlResolver.resolve(finalEntry, policy);
            String storageKey = request.cacheKey().toStorageKey();
            AtomicBoolean remoteCommitted = new AtomicBoolean(false);
            Mono<Void> remote = policy.isRemoteEnabled()
                    ? Mono.defer(() -> remoteStore.put(storageKey, finalEntry, ttl)).then(Mono.fromRunnable(() -> {
                        remoteCommitted.set(true);
                        mutationObserver.recordRemotePut(request.cacheKey(), request.policyName(),
                                remoteStore.storeName());
                    })) : Mono.empty();
            Mono<Void> local = policy.isLocalEnabled() ? Mono.fromRunnable(() -> {
                localStore.put(storageKey, finalEntry, ttl);
                mutationObserver.recordLocalPut(request.cacheKey(), request.policyName(), localStore.storeName());
            }) : Mono.empty();
            return remote.then(local).onErrorResume(RuntimeException.class, runtimeException -> {
                QuickCacheException translated = mutationObserver.recordMutationFailure(QuickCacheOperationType.PUT,
                        CacheEventStages.WRITE, request.cacheKey(), request.policyName(), runtimeException);
                if (remoteCommitted.get()) {
                    return publishInvalidationReactive(QuickCacheOperationType.PUT, request.cacheKey(),
                            request.policyName(), storageKey, policy)
                        .then(Mono.error(translated));
                }
                return Mono.error(translated);
            })
                .then(Mono.defer(() -> publishInvalidationReactive(QuickCacheOperationType.PUT, request.cacheKey(),
                        request.policyName(), storageKey, policy)));
        });
    }

    private Mono<Void> mutateEvict(QuickCacheEvictRequest request, CachePolicyDefinition policy) {
        return Mono.defer(() -> {
            String storageKey = request.cacheKey().toStorageKey();
            AtomicBoolean remoteCommitted = new AtomicBoolean(false);
            Mono<Void> remote = policy.isRemoteEnabled() ? Mono.defer(() -> remoteStore.evict(storageKey))
                .then(Mono.fromRunnable(() -> remoteCommitted.set(true))) : Mono.empty();
            Mono<Void> local = Mono.fromRunnable(() -> {
                if (policy.isLocalEnabled()) {
                    localStore.evict(storageKey);
                }
                mutationObserver.recordEvict(request.cacheKey(), request.policyName());
            });
            return remote.then(local).onErrorResume(RuntimeException.class, runtimeException -> {
                QuickCacheException translated = mutationObserver.recordMutationFailure(QuickCacheOperationType.EVICT,
                        CacheEventStages.EVICT, request.cacheKey(), request.policyName(), runtimeException);
                if (remoteCommitted.get()) {
                    return publishInvalidationReactive(QuickCacheOperationType.EVICT, request.cacheKey(),
                            request.policyName(), storageKey, policy)
                        .then(Mono.error(translated));
                }
                return Mono.error(translated);
            })
                .then(Mono.defer(() -> publishInvalidationReactive(QuickCacheOperationType.EVICT, request.cacheKey(),
                        request.policyName(), storageKey, policy)));
        });
    }

    private Mono<Void> publishInvalidationReactive(QuickCacheOperationType operationType, CacheKey cacheKey,
            String policyName, String storageKey, CachePolicyDefinition policy) {
        if (!policy.isInvalidationEnabled() || !policy.isRemoteEnabled()) {
            return Mono.empty();
        }
        if (reactiveInvalidationBus != null) {
            CacheInvalidationEvent event = new CacheInvalidationEvent(instanceId, cacheKey.cacheName(), storageKey);
            return Mono.defer(() -> reactiveInvalidationBus.publish(event))
                .onErrorResume(RuntimeException.class, runtimeException -> {
                    mutationObserver.recordInvalidationFailure(operationType, cacheKey, policyName, runtimeException);
                    return Mono.empty();
                });
        }
        // 回退到同步 CacheInvalidationBus 时切至 boundedElastic，避免阻塞 Netty/Reactor 事件循环线程。
        return Mono
            .<Void>fromRunnable(() -> mutationObserver.publishInvalidation(invalidationBus, instanceId, operationType,
                    cacheKey, policyName, storageKey, policy))
            .subscribeOn(Schedulers.boundedElastic());
    }

    private Mono<Void> withExplicitLease(String storageKey, String leaseKey, CachePolicyDefinition policy,
            Mono<Void> operation) {
        long deadline = System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos();
        return Mono.usingWhen(
                acquireLeaseWithRetry(storageKey, leaseKey, policy, deadline).map(lease -> startRenewal(lease, policy)),
                session -> Mono.defer(() -> {
                    if (!session.isValid()) {
                        return Mono.error(
                                new CacheLockException("缓存租约续期失效，变更未执行", null, java.util.Map.of("leaseKey", leaseKey)));
                    }
                    return Mono.firstWithSignal(operation, session.lostError(leaseKey));
                }), ReactiveLeaseSession::close, (session, failure) -> session.close(), ReactiveLeaseSession::close);
    }

    private Mono<ReactiveCacheLease> acquireLeaseWithRetry(String storageKey, String leaseKey,
            CachePolicyDefinition policy, long deadline) {
        return Mono.defer(() -> {
            if (System.nanoTime() >= deadline) {
                return Mono.error(new CacheLockException("获取缓存租约超时", null, java.util.Map.of("leaseKey", leaseKey)));
            }
            return leaseService.tryAcquire(leaseKey, policy.getLeaseTime()).switchIfEmpty(Mono.defer(() -> {
                Duration waitSlice = computeWaitSlice(deadline);
                if (waitSlice.isZero() || waitSlice.isNegative()) {
                    return Mono.error(new CacheLockException("获取缓存租约超时", null, java.util.Map.of("leaseKey", leaseKey)));
                }
                return waitForChange(storageKey, waitSlice)
                    .then(acquireLeaseWithRetry(storageKey, leaseKey, policy, deadline));
            }));
        });
    }

    private ReactiveLeaseSession startRenewal(ReactiveCacheLease lease, CachePolicyDefinition policy) {
        AtomicBoolean valid = new AtomicBoolean(true);
        Sinks.One<Void> lostSignal = Sinks.one();
        Disposable renewal = Flux.interval(policy.getLeaseRenewInterval())
            .concatMap(ignored -> lease.renew(policy.getLeaseTime()).onErrorReturn(false))
            .takeWhile(renewed -> {
                if (Boolean.TRUE.equals(renewed)) {
                    return true;
                }
                valid.set(false);
                lostSignal.tryEmitEmpty();
                return false;
            })
            .subscribe(ignored -> {
            }, error -> {
                valid.set(false);
                lostSignal.tryEmitEmpty();
            });
        return new ReactiveLeaseSession(lease, valid, lostSignal, renewal);
    }

    private static final class ReactiveLeaseSession {

        private final ReactiveCacheLease lease;

        private final AtomicBoolean valid;

        private final Sinks.One<Void> lostSignal;

        private final Disposable renewal;

        private final AtomicBoolean closed = new AtomicBoolean();

        private ReactiveLeaseSession(ReactiveCacheLease lease, AtomicBoolean valid, Sinks.One<Void> lostSignal,
                Disposable renewal) {
            this.lease = lease;
            this.valid = valid;
            this.lostSignal = lostSignal;
            this.renewal = renewal;
        }

        boolean isValid() {
            return valid.get();
        }

        Mono<Void> lostError(String leaseKey) {
            return lostSignal.asMono()
                .then(Mono
                    .error(new CacheLockException("缓存租约续期失效，变更未执行", null, java.util.Map.of("leaseKey", leaseKey))));
        }

        Mono<Void> close() {
            return Mono.defer(() -> {
                if (!closed.compareAndSet(false, true)) {
                    return Mono.empty();
                }
                renewal.dispose();
                return lease.release();
            });
        }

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

}
