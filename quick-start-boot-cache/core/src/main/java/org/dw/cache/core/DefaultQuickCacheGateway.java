package org.dw.cache.core;

import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.exception.CacheLoadTimeoutException;
import org.dw.cache.api.gateway.CacheableExecutionSupport;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheLease;
import org.dw.cache.api.port.CacheLeaseService;
import org.dw.cache.api.port.CacheValueLoader;
import org.dw.cache.core.support.NoopCacheLeaseService;

/**
 * 同步缓存网关。
 * <p>
 * 注解入口和编程式入口最终都通过该执行语义完成读取、回源和变更。
 */
public class DefaultQuickCacheGateway implements CacheableExecutionSupport {

    private final CacheReadCoordinator readCoordinator;

    private final CacheWriteCoordinator writeCoordinator;

    private final CachePolicyResolver policyResolver;

    private final SyncSingleFlight singleFlight;

    private final CacheLeaseService leaseService;

    private final CacheLeaseCoordinator leaseCoordinator;

    private final CacheRefreshCoordinator refreshCoordinator;

    private final CacheChangeSignalHub changeSignals;

    private final CacheLoadExecutor loadExecutor;

    private final ReentrantLock waitLock = new ReentrantLock();

    private final Condition cacheChanged = waitLock.newCondition();

    public DefaultQuickCacheGateway(CacheReadCoordinator readCoordinator, CacheWriteCoordinator writeCoordinator,
            CachePolicyResolver policyResolver, SyncSingleFlight singleFlight, CacheLeaseService leaseService,
            CacheLeaseCoordinator leaseCoordinator) {
        this(readCoordinator, writeCoordinator, policyResolver, singleFlight, leaseService, leaseCoordinator, null,
                null, null);
    }

    public DefaultQuickCacheGateway(CacheReadCoordinator readCoordinator, CacheWriteCoordinator writeCoordinator,
            CachePolicyResolver policyResolver, SyncSingleFlight singleFlight, CacheLeaseService leaseService,
            CacheLeaseCoordinator leaseCoordinator, CacheRefreshCoordinator refreshCoordinator) {
        this(readCoordinator, writeCoordinator, policyResolver, singleFlight, leaseService, leaseCoordinator,
                refreshCoordinator, null, null);
    }

    public DefaultQuickCacheGateway(CacheReadCoordinator readCoordinator, CacheWriteCoordinator writeCoordinator,
            CachePolicyResolver policyResolver, SyncSingleFlight singleFlight, CacheLeaseService leaseService,
            CacheLeaseCoordinator leaseCoordinator, CacheRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals) {
        this(readCoordinator, writeCoordinator, policyResolver, singleFlight, leaseService, leaseCoordinator,
                refreshCoordinator, changeSignals, null);
    }

    public DefaultQuickCacheGateway(CacheReadCoordinator readCoordinator, CacheWriteCoordinator writeCoordinator,
            CachePolicyResolver policyResolver, SyncSingleFlight singleFlight, CacheLeaseService leaseService,
            CacheLeaseCoordinator leaseCoordinator, CacheRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals, CacheLoadExecutor loadExecutor) {
        this.readCoordinator = readCoordinator;
        this.writeCoordinator = writeCoordinator;
        this.policyResolver = policyResolver;
        this.singleFlight = singleFlight;
        this.leaseService = leaseService == null ? new NoopCacheLeaseService() : leaseService;
        this.leaseCoordinator = leaseCoordinator;
        this.refreshCoordinator = refreshCoordinator;
        this.changeSignals = changeSignals;
        this.loadExecutor = loadExecutor;
    }

    public boolean hasRemoteStore() {
        return readCoordinator.hasRemoteStore() && writeCoordinator.hasRemoteStore();
    }

    public boolean hasInvalidationBus() {
        return writeCoordinator.hasInvalidationBus();
    }

    private void requirePorts(CachePolicyDefinition policy, boolean writeOperation) {
        if (policy.isRemoteEnabled() && !hasRemoteStore()) {
            throw new CacheConfigurationException("缓存策略启用了远程存储，但同步网关未装配可用的 RemoteCacheStore", null,
                    java.util.Map.of("policy", policy.getName()));
        }
        if (writeOperation && policy.isInvalidationEnabled() && policy.isRemoteEnabled() && !hasInvalidationBus()) {
            throw new CacheConfigurationException("缓存策略启用了失效广播，但同步网关未装配可用的 CacheInvalidationBus", null,
                    java.util.Map.of("policy", policy.getName()));
        }
    }

    @Override
    public <T> Optional<T> get(QuickCacheGetRequest<T> request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        requirePorts(policy, false);
        return readCoordinator.read(request, policy).asOptional();
    }

    @Override
    public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader) {
        return getOrLoad(request, loader, value -> true);
    }

    <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader, Predicate<T> cacheDecision) {
        return getOrLoad(request, loader, loader, cacheDecision);
    }

    @Override
    public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader,
            CacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        requirePorts(policy, true);
        QuickCacheGetRequest<T> getRequest = new QuickCacheGetRequest<>(request.cacheKey(), request.policyName(),
                request.valueType());
        CacheReadCoordinator.ReadResult<T> cached = readCoordinator.read(getRequest, policy);
        if (cached.hit()) {
            if (cached.refreshSuggested() && refreshCoordinator != null) {
                refreshCoordinator.submit(request.cacheKey().toStorageKey(), policy.getRefreshCooldown(),
                        () -> refresh(request, refreshLoader, cacheDecision, policy));
            }
            return cached.value();
        }
        try {
            return singleFlight.execute(request.cacheKey().toStorageKey(),
                    () -> loadWithLease(request, getRequest, loader, cacheDecision, policy));
        }
        catch (RuntimeException exception) {
            throw exception;
        }
        catch (Exception exception) {
            throw new IllegalStateException("缓存回源失败", exception);
        }
    }

    private <T> void refresh(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader, Predicate<T> cacheDecision,
            CachePolicyDefinition policy) {
        try {
            singleFlight.execute(request.cacheKey().toStorageKey(), () -> {
                CacheLease lease = acquireLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(),
                        policy);
                try (CacheLeaseCoordinator.LeaseSession session = leaseCoordinator.start(lease, policy.getLeaseTime(),
                        policy.getLeaseRenewInterval())) {
                    T value = executeLoader(request, loader, policy);
                    if (session.valid() && cacheDecision.test(value)) {
                        writeCoordinator.put(request.cacheKey(), request.policyName(), value, policy);
                        signalCacheChanged();
                    }
                    return value;
                }
            });
        }
        catch (RuntimeException exception) {
            throw exception;
        }
        catch (Exception exception) {
            throw new IllegalStateException("缓存后台刷新失败", exception);
        }
    }

    @Override
    public <T> void put(QuickCachePutRequest<T> request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        requirePorts(policy, true);
        CacheLease lease = acquireLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy);
        try (CacheLeaseCoordinator.LeaseSession session = leaseCoordinator.start(lease, policy.getLeaseTime(),
                policy.getLeaseRenewInterval())) {
            if (!session.valid()) {
                throw new CacheLockException("缓存租约续期失效，写入未执行", null,
                        java.util.Map.of("leaseKey", request.cacheKey().toLeaseKey()));
            }
            writeCoordinator.put(request.cacheKey(), request.policyName(), request.value(), policy);
            signalCacheChanged();
        }
    }

    @Override
    public void evict(QuickCacheEvictRequest request) {
        CachePolicyDefinition policy = policyResolver.resolve(request.policyName());
        requirePorts(policy, true);
        CacheLease lease = acquireLease(request.cacheKey().toStorageKey(), request.cacheKey().toLeaseKey(), policy);
        try (CacheLeaseCoordinator.LeaseSession session = leaseCoordinator.start(lease, policy.getLeaseTime(),
                policy.getLeaseRenewInterval())) {
            if (!session.valid()) {
                throw new CacheLockException("缓存租约续期失效，删除未执行", null,
                        java.util.Map.of("leaseKey", request.cacheKey().toLeaseKey()));
            }
            writeCoordinator.evict(request.cacheKey(), request.policyName(), policy);
            signalCacheChanged();
        }
    }

    private <T> T loadWithLease(QuickCacheLoadRequest<T> request, QuickCacheGetRequest<T> getRequest,
            CacheValueLoader<T> loader, Predicate<T> cacheDecision, CachePolicyDefinition policy) {
        long deadline = System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos();
        while (System.nanoTime() < deadline) {
            Optional<CacheLease> lease = leaseService.tryAcquire(request.cacheKey().toLeaseKey(),
                    policy.getLeaseTime());
            if (lease.isPresent()) {
                try (CacheLeaseCoordinator.LeaseSession session = leaseCoordinator.start(lease.get(),
                        policy.getLeaseTime(), policy.getLeaseRenewInterval())) {
                    CacheReadCoordinator.ReadResult<T> retry = readCoordinator.read(getRequest, policy);
                    if (retry.hit()) {
                        return retry.value();
                    }
                    T value = executeLoader(request, loader, policy);
                    if (session.valid() && cacheDecision.test(value)) {
                        writeCoordinator.put(request.cacheKey(), request.policyName(), value, policy);
                        signalCacheChanged();
                    }
                    return value;
                }
            }
            CacheReadCoordinator.ReadResult<T> followerRead = readCoordinator.read(getRequest, policy);
            if (followerRead.hit()) {
                return followerRead.value();
            }
            awaitChange(request.cacheKey().toStorageKey(), deadline);
        }
        throw new CacheLockException("等待缓存租约超时", null, java.util.Map.of("cacheName", request.cacheKey().cacheName(),
                "entryKey", request.cacheKey().entryKey()));
    }

    private <T> T executeLoader(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader,
            CachePolicyDefinition policy) {
        if (loadExecutor == null)
            return loader.load();
        try {
            return loadExecutor.execute(loader, policy.getLoadTimeout());
        }
        catch (java.util.concurrent.TimeoutException timeoutException) {
            throw new CacheLoadTimeoutException("缓存回源超时", timeoutException, java.util.Map.of("cacheName",
                    request.cacheKey().cacheName(), "entryKey", request.cacheKey().entryKey()));
        }
        catch (RuntimeException runtimeException) {
            throw runtimeException;
        }
        catch (Exception exception) {
            throw new IllegalStateException("缓存回源执行失败", exception);
        }
    }

    private CacheLease acquireLease(String storageKey, String leaseKey, CachePolicyDefinition policy) {
        long deadline = System.nanoTime() + policy.getLeaseAcquireTimeout().toNanos();
        while (System.nanoTime() < deadline) {
            Optional<CacheLease> lease = leaseService.tryAcquire(leaseKey, policy.getLeaseTime());
            if (lease.isPresent()) {
                return lease.get();
            }
            awaitChange(storageKey, deadline);
        }
        throw new CacheLockException("获取缓存租约超时", null, java.util.Map.of("leaseKey", leaseKey));
    }

    private void awaitChange(String storageKey, long deadline) {
        long remaining = Math.min(TimeUnit.MILLISECONDS.toNanos(50), deadline - System.nanoTime());
        if (remaining <= 0) {
            return;
        }
        if (storageKey != null && changeSignals != null) {
            changeSignals.awaitSync(storageKey, java.time.Duration.ofNanos(remaining));
            return;
        }
        waitLock.lock();
        try {
            cacheChanged.awaitNanos(remaining);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CacheLockException("等待缓存变化时被中断", exception, java.util.Map.of());
        }
        finally {
            waitLock.unlock();
        }
    }

    private void signalCacheChanged() {
        // 本机等待者通常由 single-flight 唤醒；该信号同时覆盖显式写入和删除场景。
        waitLock.lock();
        try {
            cacheChanged.signalAll();
        }
        finally {
            waitLock.unlock();
        }
    }

}
