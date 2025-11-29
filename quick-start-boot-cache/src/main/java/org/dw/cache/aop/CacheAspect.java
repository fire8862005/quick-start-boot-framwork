package org.dw.cache.aop;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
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
import org.dw.cache.spi.CacheKey;
import org.dw.cache.spi.CacheKeyGenerator;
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
    private final CacheKeyGenerator keyGenerator;
    private final SpelEvaluator spel;
    private final CacheVersionStrategy timestampVersionStrategy;
    private final CacheVersionStrategy incrementVersionStrategy;
    private final CacheRateLimiter rateLimiter;
    private final CacheCircuitBreaker circuitBreaker;
    private final BackgroundRefreshExecutor backgroundRefreshExecutor;
    private final CacheRefreshProperties refreshProperties;
    private final DefaultPolicyResolver policyResolver;
    private final ConcurrentHashMap<CacheKey, CompletableFuture<Object>> inflight = new ConcurrentHashMap<>();
    public CacheAspect(CacheFacade cacheFacade,
                       CacheKeyGenerator keyGenerator,
                       SpelEvaluator spel,
                       CacheVersionStrategy timestampVersionStrategy,
                       CacheVersionStrategy incrementVersionStrategy,
                       CacheRateLimiter rateLimiter,
                       CacheCircuitBreaker circuitBreaker,
                       BackgroundRefreshExecutor backgroundRefreshExecutor,
                       CacheRefreshProperties refreshProperties) {
        this.cacheFacade = cacheFacade;
        this.keyGenerator = keyGenerator;
        this.spel = spel;
        this.timestampVersionStrategy = timestampVersionStrategy;
        this.incrementVersionStrategy = incrementVersionStrategy;
        this.rateLimiter = rateLimiter;
        this.circuitBreaker = circuitBreaker;
        this.backgroundRefreshExecutor = backgroundRefreshExecutor;
        this.refreshProperties = refreshProperties;
        this.policyResolver = new DefaultPolicyResolver(spel);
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
        Duration defaultLogical = policyResolver.resolveDefaultLogical(ctx, classCfg, refreshProperties);
        Duration logicalTtl = spel.evalDuration(ctx, cacheableX.logicalTtl(), defaultLogical);
        Duration defaultCooldown = policyResolver.resolveDefaultCooldown(ctx, classCfg, refreshProperties);
        Duration cooldown = spel.evalDuration(ctx, cacheableX.refreshCooldown(), defaultCooldown);

        CacheKey cacheKey = keyGenerator.generate(namespace, entity, id, version, attrs);

        if (isMono(returnType)) {
            return handleMonoCacheable(pjp, method, cacheableX, ctx, cacheKey, defaultLogical, cooldown);
        } else if (isCompletionStage(returnType)) {
            return handleStageCacheable(pjp, method, cacheableX, ctx, cacheKey, defaultLogical, cooldown);
        } else if (isFlux(returnType)) {
            // Flux: 仅做熔断时长统计，不做缓存（避免收敛集合破坏语义）
            return proceedWithCircuit(pjp, method);
        }

        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(cacheKey, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                // 过期后后台刷新
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefresh(pjp, method, cacheKey, logicalTtl, cooldown, spel.evalDuration(ctx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return (val instanceof NullValue) ? null : val;
            }
            return singleFlightLogical(pjp, method, cacheableX, ctx, cacheKey, logicalTtl, cooldown, classCfg);
        } else {
            Optional<?> cached = cacheFacade.get(cacheKey, Object.class);
            if (cached.isPresent()) {
                Object cv = cached.get();
                return (cv instanceof NullValue) ? null : cv;
            }
        }

        return singleFlightPlain(pjp, method, cacheableX, ctx, cacheKey, classCfg);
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
        CacheKey cacheKey = keyGenerator.generate(namespace, entity, id, version, attrs);
        Duration defaultTtl = policyResolver.resolveDefaultTtl(ctx, classCfg);
        Duration ttl = spel.evalDuration(ctx, updateX.ttl(), defaultTtl);
        // 异步类型单独处理
        if (result instanceof CompletionStage<?> stage) {
            return stage.whenComplete((val, ex) -> {
                if (ex == null) {
                    EvaluationContext c2 = spel.buildContext(method, pjp.getArgs(), val);
                    Duration ttl2 = spel.evalDuration(c2, updateX.ttl(), defaultTtl);
                    //noinspection unchecked
                    cacheFacade.put(cacheKey, val == null ? NullValue.INSTANCE : val, ttl2);
                }
            });
        }
        if (result instanceof Mono<?> mono) {
            return mono.doOnSuccess(val -> {
                EvaluationContext c2 = spel.buildContext(method, pjp.getArgs(), val);
                Duration ttl2 = spel.evalDuration(c2, updateX.ttl(), defaultTtl);
                //noinspection unchecked
                cacheFacade.put(cacheKey, val == null ? NullValue.INSTANCE : val, ttl2);
            });
        }
        // 同步
        //noinspection unchecked
        cacheFacade.put(cacheKey, result == null ? NullValue.INSTANCE : result, ttl);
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
        String version = resolveVersion(VersionStrategyType.FIXED, namespace, entity, id, spel.evalString(ctx, evictX.version(), ""));
        Map<String, Object> attrs = spel.evalMap(ctx, evictX.attrs());
        CacheKey cacheKey = keyGenerator.generate(namespace, entity, id, version, attrs);
        if (result instanceof CompletionStage<?> stage) {
            return stage.whenComplete((val, ex) -> cacheFacade.evict(cacheKey));
        }
        if (result instanceof Mono<?> mono) {
            return mono.doOnSuccess(v -> cacheFacade.evict(cacheKey));
        }
        cacheFacade.evict(cacheKey);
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
        long start = System.nanoTime();
        try {
            Object res = pjp.proceed();
            long dur = System.nanoTime() - start;
            circuitBreaker.onSuccess(resource, dur, TimeUnit.NANOSECONDS);
            return res;
        } catch (Throwable t) {
            long dur = System.nanoTime() - start;
            circuitBreaker.onError(resource, dur, TimeUnit.NANOSECONDS, t);
            throw t;
        }
    }

    private boolean isCompletionStage(Class<?> type) {
        return CompletionStage.class.isAssignableFrom(type);
    }

    private boolean isMono(Class<?> type) {
        try {
            Class<?> monoClass = Class.forName("reactor.core.publisher.Mono");
            return monoClass.isAssignableFrom(type);
        } catch (Throwable ignored) {
            return "reactor.core.publisher.Mono".equals(type.getName());
        }
    }

    private boolean isFlux(Class<?> type) {
        try {
            Class<?> fluxClass = Class.forName("reactor.core.publisher.Flux");
            return fluxClass.isAssignableFrom(type);
        } catch (Throwable ignored) {
            return "reactor.core.publisher.Flux".equals(type.getName());
        }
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
                                        CacheKey cacheKey,
                                        Duration logicalTtl, Duration cooldown) throws Throwable {
        Class<?> valueType = resolveAsyncValueType(method);
        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(cacheKey, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefreshAsync(pjp, method, cacheKey, logicalTtl, cooldown,
                            spel.evalDuration(baseCtx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return CompletableFuture.completedFuture(val instanceof NullValue ? null : val);
            }
        } else {
            Optional<?> cached = cacheFacade.get(cacheKey, Object.class);
            if (cached.isPresent()) {
                Object cv = cached.get();
                return CompletableFuture.completedFuture(cv instanceof NullValue ? null : cv);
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
                        cacheFacade.put(cacheKey, le, ttl);
                    } else {
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(cacheKey, val == null ? NullValue.INSTANCE : val, ttl);
                    }
                }
            });
        }
        return proceed;
    }

    private Object handleMonoCacheable(ProceedingJoinPoint pjp, Method method, CacheableX cacheableX, EvaluationContext baseCtx,
                                       CacheKey cacheKey,
                                       Duration logicalTtl, Duration cooldown) throws Throwable {
        if (logicalTtl != null && !logicalTtl.isZero() && !logicalTtl.isNegative()) {
            Optional<LogicalEntry> cachedEntry = cacheFacade.get(cacheKey, LogicalEntry.class);
            long now = System.currentTimeMillis();
            if (cachedEntry.isPresent()) {
                LogicalEntry le = cachedEntry.get();
                Object val = le.getValue();
                if (le.isLogicallyExpired(now) && le.cooldownSatisfied(now)) {
                    scheduleRefreshAsync(pjp, method, cacheKey, logicalTtl, cooldown,
                            spel.evalDuration(baseCtx, cacheableX.ttl(), null));
                    le.setLastRefreshAtMillis(now);
                }
                return Mono.justOrEmpty(val instanceof NullValue ? null : val);
            }
        }
        Optional<?> cached = cacheFacade.get(cacheKey, Object.class);
        if (cached.isPresent()) {
            Object cv = cached.get();
            return Mono.justOrEmpty(cv instanceof NullValue ? null : cv);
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
                        cacheFacade.put(cacheKey, le, ttl);
                    } else {
                        Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), null);
                        //noinspection unchecked
                        cacheFacade.put(cacheKey, val == null ? NullValue.INSTANCE : val, ttl);
                    }
                }
            });
        }
        return proceed;
    }

    private void scheduleRefreshAsync(ProceedingJoinPoint pjp, Method method,
                                      CacheKey cacheKey, Duration logicalTtl, Duration cooldown, Duration ttl) {
        backgroundRefreshExecutor.submit(() -> {
            try {
                SKIP_CACHE.set(true);
                Object res = proceedWithCircuit(pjp, method);
                if (res instanceof CompletionStage<?> stage) {
                    stage.whenComplete((val, ex) -> {
                        if (ex == null) {
                            long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                            LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                    expireAt, System.currentTimeMillis(), cooldown.toMillis());
                            cacheFacade.put(cacheKey, le, ttl);
                        }
                    });
                } else if (res instanceof Mono<?> mono) {
                    mono.doOnSuccess(val -> {
                        long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                        LogicalEntry<Object> le = new LogicalEntry<>(val == null ? NullValue.INSTANCE : val,
                                expireAt, System.currentTimeMillis(), cooldown.toMillis());
                        cacheFacade.put(cacheKey, le, ttl);
                    }).subscribe();
                } else {
                    // 同步回源
                    long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                    LogicalEntry<Object> le = new LogicalEntry<>(res == null ? NullValue.INSTANCE : res,
                            expireAt, System.currentTimeMillis(), cooldown.toMillis());
                    cacheFacade.put(cacheKey, le, ttl);
                }
            } catch (Throwable ignored) {
            } finally {
                SKIP_CACHE.remove();
            }
        });
    }

    private void scheduleRefresh(ProceedingJoinPoint pjp, Method method,
                                 CacheKey cacheKey, Duration logicalTtl, Duration cooldown, Duration ttl) {
        backgroundRefreshExecutor.submit(() -> {
            try {
                SKIP_CACHE.set(true);
                Object newVal = proceedWithCircuit(pjp, method);
                long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                LogicalEntry<Object> le = new LogicalEntry<>(newVal == null ? NullValue.INSTANCE : newVal,
                        expireAt, System.currentTimeMillis(), cooldown.toMillis());
                cacheFacade.put(cacheKey, le, ttl);
            } catch (Throwable ignored) {
            } finally {
                SKIP_CACHE.remove();
            }
        });
    }

    private Object singleFlightLogical(ProceedingJoinPoint pjp, Method method, CacheableX cacheableX, EvaluationContext baseCtx,
                                       CacheKey cacheKey, Duration logicalTtl, Duration cooldown, CacheConfigX classCfg) throws Throwable {
        CompletableFuture<Object> existing = inflight.putIfAbsent(cacheKey, new CompletableFuture<>());
        if (existing != null) {
            try {
                Object res = existing.get();
                return res;
            } catch (Exception e) {
                Object result = proceedWithCircuit(pjp, method);
                EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), result);
                if (spel.evalBool(ctx2, cacheableX.unless(), false)) {
                    return result;
                }
                long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
                LogicalEntry<Object> le = new LogicalEntry<>(result == null ? NullValue.INSTANCE : result,
                        expireAt, System.currentTimeMillis(), cooldown.toMillis());
                Duration defaultTtl = policyResolver.resolveDefaultTtl(ctx2, classCfg);
                Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), defaultTtl);
                cacheFacade.put(cacheKey, le, ttl);
                return result;
            }
        }
        CompletableFuture<Object> leaderFuture = inflight.get(cacheKey);
        try {
            Object result = proceedWithCircuit(pjp, method);
            EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), result);
            if (spel.evalBool(ctx2, cacheableX.unless(), false)) {
                leaderFuture.complete(result);
                return result;
            }
            long expireAt = System.currentTimeMillis() + logicalTtl.toMillis();
            LogicalEntry<Object> le = new LogicalEntry<>(result == null ? NullValue.INSTANCE : result,
                    expireAt, System.currentTimeMillis(), cooldown.toMillis());
            Duration defaultTtl = policyResolver.resolveDefaultTtl(ctx2, classCfg);
            Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), defaultTtl);
            cacheFacade.put(cacheKey, le, ttl);
            leaderFuture.complete(result);
            return result;
        } finally {
            inflight.remove(cacheKey);
        }
    }

    private Object singleFlightPlain(ProceedingJoinPoint pjp, Method method, CacheableX cacheableX, EvaluationContext baseCtx,
                                     CacheKey cacheKey, CacheConfigX classCfg) throws Throwable {
        CompletableFuture<Object> existing2 = inflight.putIfAbsent(cacheKey, new CompletableFuture<>());
        if (existing2 != null) {
            try {
                Object res = existing2.get();
                return res instanceof NullValue ? null : res;
            } catch (Exception e) {
                Object result = proceedWithCircuit(pjp, method);
                EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), result);
                if (spel.evalBool(ctx2, cacheableX.unless(), false)) {
                    return result;
                }
                Duration defaultTtl = policyResolver.resolveDefaultTtl(ctx2, classCfg);
                Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), defaultTtl);
                cacheFacade.put(cacheKey, result == null ? NullValue.INSTANCE : result, ttl);
                return result;
            }
        }
        CompletableFuture<Object> leaderFuture2 = inflight.get(cacheKey);
        try {
            Object result = proceedWithCircuit(pjp, method);
            EvaluationContext ctx2 = spel.buildContext(method, pjp.getArgs(), result);
            if (spel.evalBool(ctx2, cacheableX.unless(), false)) {
                leaderFuture2.complete(result);
                return result;
            }
            Duration defaultTtl = policyResolver.resolveDefaultTtl(ctx2, classCfg);
            Duration ttl = spel.evalDuration(ctx2, cacheableX.ttl(), defaultTtl);
            cacheFacade.put(cacheKey, result == null ? NullValue.INSTANCE : result, ttl);
            leaderFuture2.complete(result);
            return result;
        } finally {
            inflight.remove(cacheKey);
        }
    }
}

