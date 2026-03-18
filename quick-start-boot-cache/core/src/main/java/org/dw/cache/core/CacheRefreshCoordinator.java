package org.dw.cache.core;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.function.Consumer;

import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheLockToken;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.support.NoopCacheLockService;

import reactor.core.publisher.Mono;

/**
 * 缓存后台刷新协调器。
 * <p>
 * 专门负责“逻辑过期命中后先返回旧值、后台再刷新”的那条异步路径，
 * 同时做本地刷新窗口和可选远程租约控制。
 */
public class CacheRefreshCoordinator {

    private final CacheFailureHandler failureHandler;
    private final QuickCacheEventPublisher eventPublisher;
    private final CacheFailureTranslator failureTranslator;
    private final ScheduledExecutorService refreshExecutor;
    private final CacheLockService refreshLockService;
    private final java.util.concurrent.ConcurrentHashMap<String, Long> localRefreshWindows = new java.util.concurrent.ConcurrentHashMap<>();

    public CacheRefreshCoordinator(CacheFailureHandler failureHandler,
                                   QuickCacheEventPublisher eventPublisher,
                                   CacheFailureTranslator failureTranslator,
                                   ScheduledExecutorService refreshExecutor,
                                   CacheLockService refreshLockService) {
        this.failureHandler = failureHandler;
        this.eventPublisher = eventPublisher;
        this.failureTranslator = failureTranslator;
        this.refreshExecutor = refreshExecutor == null
                ? Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "quick-cache-refresh");
            thread.setDaemon(true);
            return thread;
        })
                : refreshExecutor;
        this.refreshLockService = refreshLockService == null ? new NoopCacheLockService() : refreshLockService;
    }

    public void scheduleRefresh(CacheKey cacheKey,
                                String policyName,
                                Class<?> valueType,
                                CachePolicyDefinition policy,
                                Supplier<Object> loader,
                                CacheOperationDescriptor.ReturnStyle returnStyle,
                                Consumer<Object> successConsumer) {
        if (!tryAcquireRefreshPermit(cacheKey, policy)) {
            return;
        }
        // 刷新任务放到独立线程池执行，避免刷新慢查询阻塞当前读请求线程。
        refreshExecutor.execute(() -> {
            try {
                Object loaded = loader.get();
                if (returnStyle == CacheOperationDescriptor.ReturnStyle.COMPLETION_STAGE && loaded instanceof CompletionStage<?> stage) {
                    stage.whenComplete((value, failure) -> handleRefreshCompletion(cacheKey, policyName, policy, value, failure, successConsumer));
                    return;
                }
                if (returnStyle == CacheOperationDescriptor.ReturnStyle.MONO && loaded instanceof Mono<?> mono) {
                    mono.doOnSuccess(value -> handleRefreshCompletion(cacheKey, policyName, policy, value, null, successConsumer))
                            .doOnError(error -> handleRefreshCompletion(cacheKey, policyName, policy, null, error, successConsumer))
                            .subscribe();
                    return;
                }
                handleRefreshCompletion(cacheKey, policyName, policy, loaded, null, successConsumer);
            } catch (Throwable throwable) {
                handleRefreshCompletion(cacheKey, policyName, policy, null, throwable, successConsumer);
            }
        });
    }

    private boolean tryAcquireRefreshPermit(CacheKey cacheKey, CachePolicyDefinition policy) {
        long cooldownMillis = resolveCooldownMillis(policy);
        if (cooldownMillis <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        String refreshKey = cacheKey.toStorageKey();
        Optional<CacheLockToken> remoteLease = Optional.empty();
        if (policy.isRemoteEnabled() && !(refreshLockService instanceof NoopCacheLockService)) {
            // 远程层开启时，会额外用 refresh:* 键做一个跨实例刷新租约，避免多个节点同时刷新同一 key。
            remoteLease = refreshLockService.tryLock("refresh:" + refreshKey, java.time.Duration.ZERO,
                    java.time.Duration.ofMillis(cooldownMillis));
            if (remoteLease.isEmpty()) {
                return false;
            }
        }
        final long expireAt = now + cooldownMillis;
        final boolean[] acquired = {false};
        localRefreshWindows.compute(refreshKey, (key, oldExpireAt) -> {
            if (oldExpireAt != null && oldExpireAt > now) {
                return oldExpireAt;
            }
            acquired[0] = true;
            return expireAt;
        });
        if (!acquired[0]) {
            remoteLease.ifPresent(CacheLockToken::close);
            return false;
        }
        refreshExecutor.schedule(() -> localRefreshWindows.remove(refreshKey, expireAt), cooldownMillis, TimeUnit.MILLISECONDS);
        remoteLease.ifPresent(token -> refreshExecutor.schedule(() -> closeQuietly(token), cooldownMillis, TimeUnit.MILLISECONDS));
        return true;
    }

    private long resolveCooldownMillis(CachePolicyDefinition policy) {
        if (policy.getRefreshCooldown() == null || policy.getRefreshCooldown().isZero() || policy.getRefreshCooldown().isNegative()) {
            return 0L;
        }
        return policy.getRefreshCooldown().toMillis();
    }

    private void handleRefreshCompletion(CacheKey cacheKey,
                                         String policyName,
                                         CachePolicyDefinition policy,
                                         Object value,
                                         Throwable failure,
                                         Consumer<Object> successConsumer) {
        if (failure == null) {
            try {
                successConsumer.accept(value);
                // 刷新成功后只发布 refresh 事件，不重复发布 put，由写入协调器负责实际写缓存。
                eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.REFRESH, cacheKey, policyName,
                        null, "background", null));
                return;
            } catch (Throwable callbackFailure) {
                failure = callbackFailure;
            }
        }
        QuickCacheException translated = failureTranslator.toRefresh(cacheKey, failure);
        failureHandler.handle(new CacheFailure(QuickCacheOperationType.CACHEABLE, cacheKey, policyName,
                "refresh", translated, true, Map.of()));
        eventPublisher.publish(new QuickCacheEvent(QuickCacheEventType.FAILURE, cacheKey, policyName,
                null, "refresh", translated));
    }

    private void closeQuietly(CacheLockToken token) {
        try {
            token.close();
        } catch (RuntimeException ignored) {
        }
    }
}
