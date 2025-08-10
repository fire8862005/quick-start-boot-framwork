package org.dw.cache.aop;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.dw.cache.aop.annotation.CacheConfigX;
import org.dw.cache.aop.annotation.CacheEvictX;
import org.dw.cache.aop.annotation.CacheUpdateX;
import org.dw.cache.aop.annotation.CacheableX;
import org.dw.cache.aop.annotation.VersionStrategyType;
import org.dw.cache.config.CacheRefreshProperties;
import org.dw.cache.core.CacheFacade;
import org.dw.cache.core.LogicalEntry;
import org.dw.cache.core.NullValue;
import org.dw.cache.refresh.BackgroundRefreshExecutor;
import org.dw.cache.spi.CacheCircuitBreaker;
import org.dw.cache.spi.CacheRateLimiter;
import org.dw.cache.spi.CacheVersionStrategy;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;

import reactor.core.publisher.Mono;

@Aspect
@Order(0)
public class CacheAspect {

    private static final ThreadLocal<Boolean> SKIP_CACHE = new ThreadLocal<>();
    private final CacheFacade cacheFacade;
    private final SpelEvaluator spel;
    private final CacheVersionStrategy timestampVersionStrategy;
    private final CacheVersionStrategy incrementVersionStrategy;
    private final CacheRateLimiter rateLimiter;
    private final CacheCircuitBreaker circuitBreaker;
    private final BackgroundRefreshExecutor backgroundRefreshExecutor;
    private final CacheRefreshProperties refreshProperties;
    public CacheAspect(CacheFacade cacheFacade, SpelEvaluator spel,
                       CacheVersionStrategy timestampVersionStrategy,
                       CacheVersionStrategy incrementVersionStrategy,
                       CacheRateLimiter rateLimiter,
                       CacheCircuitBreaker circuitBreaker,
                       BackgroundRefreshExecutor backgroundRefreshExecutor,
                       CacheRefreshProperties refreshProperties) {
        this.cacheFacade = cacheFacade;
        this.spel = spel;
        this.timestampVersionStrategy = timestampVersionStrategy;
        this.incrementVersionStrategy = incrementVersionStrategy;
        this.rateLimiter = rateLimiter;
        this.circuitBreaker = circuitBreaker;
        this.backgroundRefreshExecutor = backgroundRefreshExecutor;
        this.refreshProperties = refreshProperties;
    }

    @Around("@annotation(cacheableX)")
    public Object aroundCacheable(ProceedingJoinPoint pjp, CacheableX cacheableX) throws Throwable {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        if (Boolean.TRUE.equals(SKIP_CACHE.get())) {
            return pjp.proceed();
        }
        EvaluationContext ctx = spel.buildContext(method, pjp.getArgs(), null);

        if (!spel.evalBool(ctx, cacheableX.condition(), true)) {
            return pjp.proceed();
        }

        String resource = method.getDeclaringClass().getName() + "#" + method.getName();
        if (!rateLimiter.allow(resource) || !circuitBreaker.allow(resource)) {
            return pjp.proceed(); // 限流/熔断触发，则直接回源绕过缓存
        }

        CacheConfigX classCfg = method.getDeclaringClass().getAnnotation(CacheConfigX.class);
        String namespace = !cacheableX.namespace().isEmpty() ? cacheableX.namespace() : (classCfg != null ? classCfg.namespace() : "");
        String entity = !cacheableX.entity().isEmpty() ? cacheableX.entity() : (classCfg != null ? classCfg.entity() : "");
        String id = spel.evalString(ctx, cacheableX.key(), "");
        String version = resolveVersion(cacheableX.versionStrategy(), namespace, entity, id, spel.evalString(ctx, cacheableX.version(), ""));
        Map<String, Object> attrs = spel.evalMap(ctx, cacheableX.attrs());

        Class<?> returnType = ((MethodSignature) pjp.getSignature()).getReturnType();

        // 逻辑过期参数
        Duration defaultLogical = classCfg != null ? spel.evalDuration(ctx, classCfg.defaultLogicalTtl(), refreshProperties.getDefaultLogicalTtl()) : refreshProperties.getDefaultLogicalTtl();
        Duration logicalTtl = spel.evalDuration(ctx, cacheableX.logicalTtl(), defaultLogical);
        Duration defaultCooldown = classCfg != null ? spel.evalDuration(ctx, classCfg.defaultRefreshCooldown(), refreshProperties.getCooldown()) : refreshProperties.getCooldown();
        Duration cooldown = spel.evalDuration(ctx, cacheableX.refreshCooldown(), defaultCooldown);

        if (isMono(returnType)) {
            return handleMonoCacheable(pjp, method, cacheableX, ctx, namespace, entity, id, version, attrs, defaultLogical, cooldown);
        } else if (isCompletionStage(returnType)) {
            return handleStageCacheable(pjp, method, cacheableX, ctx, namespace, entity, id, version, attrs, defaultLogical, cooldown);
        } else if (isFlux(returnType)) {
            // Flux: 仅做熔断时长统计，不做缓存（避免收敛集合破坏语义）
            return proceedWithCircuit(pjp, method);
        }

        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(namespace, entity, id, version, attrs, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                // 过期后后台刷新
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefresh(pjp, namespace, entity, id, version, attrs, logicalTtl, cooldown, spel.evalDuration(ctx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return (val instanceof NullValue) ? null : val;
            }
            // miss：计算并包装 LogicalEntry
            Object result = proceedWithCircuit(pjp, method);
            ctx = spel.buildContext(method, pjp.getArgs(), result);
            if (spel.evalBool(ctx, cacheableX.unless(), false)) {
                return result;
            }
            long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
            LogicalEntry<Object> le = new LogicalEntry<>(result == null ? NullValue.INSTANCE : result,
                    expireAt, System.currentTimeMillis(), cooldown.toMillis());
            Duration defaultTtl = classCfg != null ? spel.evalDuration(ctx, classCfg.defaultTtl(), null) : null;
            Duration ttl = spel.evalDuration(ctx, cacheableX.ttl(), defaultTtl);
            //noinspection unchecked
            cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
            return result;
        } else {
            Optional<?> cached = cacheFacade.get(namespace, entity, id, version, attrs, (Class<?>) returnType);
            if (cached.isPresent()) {
                return cached.get();
            }
        }

        Object result = proceedWithCircuit(pjp, method);
        ctx = spel.buildContext(method, pjp.getArgs(), result);
        if (spel.evalBool(ctx, cacheableX.unless(), false)) {
            return result;
        }
        Duration defaultTtl = classCfg != null ? spel.evalDuration(ctx, classCfg.defaultTtl(), null) : null;
        Duration ttl = spel.evalDuration(ctx, cacheableX.ttl(), defaultTtl);
        //noinspection unchecked
        cacheFacade.put(namespace, entity, id, version, attrs, result, ttl);
        return result;
    }

    @Around("@annotation(updateX)")
    public Object aroundUpdate(ProceedingJoinPoint pjp, CacheUpdateX updateX) throws Throwable {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        String resource = method.getDeclaringClass().getName() + "#" + method.getName();
        if (!rateLimiter.allow(resource) || !circuitBreaker.allow(resource)) {
            return pjp.proceed();
        }
        Object result = proceedWithCircuit(pjp, method);

        EvaluationContext ctx = spel.buildContext(method, pjp.getArgs(), result);
        if (!spel.evalBool(ctx, updateX.condition(), true)) {
            return result;
        }
        CacheConfigX classCfg = method.getDeclaringClass().getAnnotation(CacheConfigX.class);
        String namespace = !updateX.namespace().isEmpty() ? updateX.namespace() : (classCfg != null ? classCfg.namespace() : "");
        String entity = !updateX.entity().isEmpty() ? updateX.entity() : (classCfg != null ? classCfg.entity() : "");
        String id = spel.evalString(ctx, updateX.key(), "");
        String version = resolveVersion(updateX.versionStrategy(), namespace, entity, id, spel.evalString(ctx, updateX.version(), ""));
        Map<String, Object> attrs = spel.evalMap(ctx, updateX.attrs());
        Duration defaultTtl = classCfg != null ? spel.evalDuration(ctx, classCfg.defaultTtl(), null) : null;
        Duration ttl = spel.evalDuration(ctx, updateX.ttl(), defaultTtl);
        // 异步类型单独处理
        if (result instanceof CompletionStage<?> stage) {
            return stage.whenComplete((val, ex) -> {
                if (ex == null) {
                    EvaluationContext c2 = spel.buildContext(method, pjp.getArgs(), val);
                    Duration ttl2 = spel.evalDuration(c2, updateX.ttl(), defaultTtl);
                    //noinspection unchecked
                    cacheFacade.put(namespace, entity, id, version, attrs, val, ttl2);
                }
            });
        }
        if (result instanceof Mono<?> mono) {
            return mono.doOnSuccess(val -> {
                EvaluationContext c2 = spel.buildContext(method, pjp.getArgs(), val);
                Duration ttl2 = spel.evalDuration(c2, updateX.ttl(), defaultTtl);
                //noinspection unchecked
                cacheFacade.put(namespace, entity, id, version, attrs, val, ttl2);
            });
        }
        // 同步
        //noinspection unchecked
        cacheFacade.put(namespace, entity, id, version, attrs, result, ttl);
        return result;
    }

    @Around("@annotation(evictX)")
    public Object aroundEvict(ProceedingJoinPoint pjp, CacheEvictX evictX) throws Throwable {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        String resource = method.getDeclaringClass().getName() + "#" + method.getName();
        if (!rateLimiter.allow(resource) || !circuitBreaker.allow(resource)) {
            return pjp.proceed();
        }
        Object result = proceedWithCircuit(pjp, method);
        EvaluationContext ctx = spel.buildContext(method, pjp.getArgs(), result);
        if (!spel.evalBool(ctx, evictX.condition(), true)) {
            return result;
        }
        CacheConfigX classCfg = method.getDeclaringClass().getAnnotation(CacheConfigX.class);
        String namespace = !evictX.namespace().isEmpty() ? evictX.namespace() : (classCfg != null ? classCfg.namespace() : "");
        String entity = !evictX.entity().isEmpty() ? evictX.entity() : (classCfg != null ? classCfg.entity() : "");
        String id = spel.evalString(ctx, evictX.key(), "");
        String version = spel.evalString(ctx, evictX.version(), "");
        Map<String, Object> attrs = spel.evalMap(ctx, evictX.attrs());
        if (result instanceof CompletionStage<?> stage) {
            return stage.whenComplete((val, ex) -> cacheFacade.evict(namespace, entity, id, version, attrs));
        }
        if (result instanceof Mono<?> mono) {
            return mono.doOnSuccess(v -> cacheFacade.evict(namespace, entity, id, version, attrs));
        }
        cacheFacade.evict(namespace, entity, id, version, attrs);
        return result;
    }

    private String resolveVersion(VersionStrategyType type, String namespace, String entity, String id, String fixed) {
        return switch (type) {
            case FIXED -> fixed == null ? "" : fixed;
            case TIMESTAMP -> timestampVersionStrategy.nextVersion(namespace, entity, id);
            case INCREMENT -> incrementVersionStrategy.nextVersion(namespace, entity, id);
        };
    }

    private Object proceedWithCircuit(ProceedingJoinPoint pjp, Method method) throws Throwable {
        String resource = method.getDeclaringClass().getName() + "#" + method.getName();
        try {
            long start = System.nanoTime();
            Object res = pjp.proceed();
            long dur = System.nanoTime() - start;
            circuitBreaker.onSuccess(resource, dur, TimeUnit.NANOSECONDS);
            return res;
        } catch (Throwable t) {
            long dur = 0L; // 若异常发生于 proceed 之前则无法准确量测
            circuitBreaker.onError(resource, dur, TimeUnit.NANOSECONDS, t);
            throw t;
        }
    }

    private boolean isCompletionStage(Class<?> type) {
        return CompletionStage.class.isAssignableFrom(type);
    }

    private boolean isMono(Class<?> type) {
        return "reactor.core.publisher.Mono".equals(type.getName());
    }

    private boolean isFlux(Class<?> type) {
        return "reactor.core.publisher.Flux".equals(type.getName());
    }

    private Class<?> resolveAsyncValueType(Method method) {
        try {
            var grt = method.getGenericReturnType();
            if (grt instanceof ParameterizedType p) {
                var t = p.getActualTypeArguments()[0];
                if (t instanceof Class<?> c) return c;
                if (t instanceof ParameterizedType p2 && p2.getRawType() instanceof Class<?> c2) return c2;
            }
        } catch (Exception ignored) {
        }
        return Object.class;
    }

    private Object handleStageCacheable(ProceedingJoinPoint pjp, Method method, CacheableX cacheableX, EvaluationContext baseCtx,
                                        String namespace, String entity, String id, String version, Map<String, Object> attrs,
                                        Duration logicalTtl, Duration cooldown) throws Throwable {
        Class<?> valueType = resolveAsyncValueType(method);
        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(namespace, entity, id, version, attrs, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefreshAsync(pjp, method, namespace, entity, id, version, attrs, logicalTtl, cooldown,
                            spel.evalDuration(baseCtx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return CompletableFuture.completedFuture(val instanceof NullValue ? null : val);
            }
        } else {
            Optional<?> cached = cacheFacade.get(namespace, entity, id, version, attrs, (Class<?>) valueType);
            if (cached.isPresent()) {
                return CompletableFuture.completedFuture(cached.get());
            }
        }

        Object proceed = pjp.proceed();
        if (proceed instanceof CompletionStage<?> stage) {
            return stage.whenComplete((val, ex) -> {
                EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), val);
                if (ex == null && !spel.evalBool(ctx2, cacheableX.unless(), false)) {
                    if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
                        long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                        LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                expireAt, System.currentTimeMillis(), cooldown.toMillis());
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
                    } else {
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(namespace, entity, id, version, attrs, val, ttl);
                    }
                }
            });
        }
        return proceed;
    }

    private Object handleMonoCacheable(ProceedingJoinPoint pjp, Method method, CacheableX cacheableX, EvaluationContext baseCtx,
                                       String namespace, String entity, String id, String version, Map<String, Object> attrs,
                                       Duration logicalTtl, Duration cooldown) throws Throwable {
        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(namespace, entity, id, version, attrs, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefreshAsync(pjp, method, namespace, entity, id, version, attrs, logicalTtl, cooldown,
                            spel.evalDuration(baseCtx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return Mono.justOrEmpty(val instanceof NullValue ? null : val);
            }
        }
        Object proceed = pjp.proceed();
        if (proceed instanceof Mono<?> mono) {
            return mono.doOnSuccess(val -> {
                EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), val);
                if (!spel.evalBool(ctx2, cacheableX.unless(), false)) {
                    if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
                        long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                        LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                expireAt, System.currentTimeMillis(), cooldown.toMillis());
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
                    } else {
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(namespace, entity, id, version, attrs, val, ttl);
                    }
                }
            });
        }
        return proceed;
    }

    private void scheduleRefreshAsync(ProceedingJoinPoint pjp, Method method,
                                      String namespace, String entity, String id, String version,
                                      Map<String, Object> attrs, Duration logicalTtl, Duration cooldown, Duration ttl) {
        backgroundRefreshExecutor.submit(() -> {
            try {
                SKIP_CACHE.set(true);
                Object res = pjp.proceed();
                if (res instanceof CompletionStage<?> stage) {
                    stage.whenComplete((val, ex) -> {
                        if (ex == null) {
                            long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                            LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                    expireAt, System.currentTimeMillis(), cooldown.toMillis());
                            cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
                        }
                    });
                } else if (res instanceof Mono<?> mono) {
                    mono.doOnSuccess(val -> {
                        long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                        LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                expireAt, System.currentTimeMillis(), cooldown.toMillis());
                        cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
                    }).subscribe();
                } else {
                    // 同步回源
                    long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                    LogicalEntry<Object> le = new LogicalEntry<>(res == null ? NullValue.INSTANCE : res,
                            expireAt, System.currentTimeMillis(), cooldown.toMillis());
                    cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
                }
            } catch (Throwable ignored) {
            } finally {
                SKIP_CACHE.remove();
            }
        });
    }

    private void scheduleRefresh(ProceedingJoinPoint pjp,
                                 String namespace, String entity, String id, String version,
                                 Map<String, Object> attrs, Duration logicalTtl, Duration cooldown, Duration ttl) {
        backgroundRefreshExecutor.submit(() -> {
            try {
                SKIP_CACHE.set(true);
                Object newVal = pjp.proceed();
                long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                LogicalEntry<Object> le = new LogicalEntry<>(newVal == null ? NullValue.INSTANCE : newVal,
                        expireAt, System.currentTimeMillis(), cooldown.toMillis());
                cacheFacade.put(namespace, entity, id, version, attrs, le, ttl);
            } catch (Throwable ignored) {
            } finally {
                SKIP_CACHE.remove();
            }
        });
    }
}

