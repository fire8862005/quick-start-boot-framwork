package org.dw.cache.autoconfigure;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.core.CacheOperationExecutor;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.Order;
import org.springframework.util.ReflectionUtils;

/**
 * QuickCache 注解切面。
 */
@Aspect
@Order(0)
public class QuickCacheAspect {

    private static final ThreadLocal<Boolean> CACHE_BYPASS = new ThreadLocal<>();
    private final CacheOperationExecutor cacheOperationExecutor;

    public QuickCacheAspect(CacheOperationExecutor cacheOperationExecutor) {
        this.cacheOperationExecutor = cacheOperationExecutor;
    }

    @Around("@annotation(cacheable)")
    public Object aroundCacheable(ProceedingJoinPoint joinPoint, QuickCacheable cacheable) throws Throwable {
        if (Boolean.TRUE.equals(CACHE_BYPASS.get())) {
            return joinPoint.proceed();
        }
        Method method = resolveMethod(joinPoint);
        return cacheOperationExecutor.executeCacheable(method,
                joinPoint.getArgs(),
                joinPoint::proceed,
                buildRefreshCallback(joinPoint, method));
    }

    @Around("@annotation(cachePut)")
    public Object aroundPut(ProceedingJoinPoint joinPoint, QuickCachePut cachePut) throws Throwable {
        if (Boolean.TRUE.equals(CACHE_BYPASS.get())) {
            return joinPoint.proceed();
        }
        return cacheOperationExecutor.executePut(resolveMethod(joinPoint), joinPoint.getArgs(), joinPoint::proceed);
    }

    @Around("@annotation(cacheEvict)")
    public Object aroundEvict(ProceedingJoinPoint joinPoint, QuickCacheEvict cacheEvict) throws Throwable {
        if (Boolean.TRUE.equals(CACHE_BYPASS.get())) {
            return joinPoint.proceed();
        }
        return cacheOperationExecutor.executeEvict(resolveMethod(joinPoint), joinPoint.getArgs(), joinPoint::proceed);
    }

    private Method resolveMethod(ProceedingJoinPoint joinPoint) {
        Method interfaceMethod = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return AopUtils.getMostSpecificMethod(interfaceMethod, joinPoint.getTarget().getClass());
    }

    private CacheOperationExecutor.InvocationCallback buildRefreshCallback(ProceedingJoinPoint joinPoint, Method targetMethod) {
        Object proxy = joinPoint.getThis();
        Method invocableMethod = AopUtils.selectInvocableMethod(targetMethod, proxy.getClass());
        Object[] args = joinPoint.getArgs().clone();
        return () -> {
            ReflectionUtils.makeAccessible(invocableMethod);
            CACHE_BYPASS.set(true);
            try {
                return invocableMethod.invoke(proxy, args);
            } catch (InvocationTargetException invocationTargetException) {
                Throwable targetException = invocationTargetException.getTargetException();
                if (targetException instanceof Exception exception) {
                    throw exception;
                }
                if (targetException instanceof Error error) {
                    throw error;
                }
                throw new IllegalStateException(targetException);
            } finally {
                CACHE_BYPASS.remove();
            }
        };
    }
}
