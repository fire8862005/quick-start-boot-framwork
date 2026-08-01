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
 * <p>
 * 这里只做方法拦截与调用委派，真正的缓存读写决策都下沉到 {@link CacheOperationExecutor}。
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
            // 后台刷新回调通过代理方法再次进入同一个切面时，需要显式绕过缓存，避免死递归。
            return joinPoint.proceed();
        }
        Method method = resolveMethod(joinPoint);
        return cacheOperationExecutor.executeCacheable(method, joinPoint.getArgs(), joinPoint::proceed,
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

    private CacheOperationExecutor.InvocationCallback buildRefreshCallback(ProceedingJoinPoint joinPoint,
            Method targetMethod) {
        Object proxy = joinPoint.getThis();
        Method invocableMethod = AopUtils.selectInvocableMethod(targetMethod, proxy.getClass());
        Object[] args = joinPoint.getArgs().clone();
        return () -> {
            ReflectionUtils.makeAccessible(invocableMethod);
            // 刷新回调仍走 Spring 代理对象执行，确保事务、校验等其他 AOP 逻辑还能保留。
            CACHE_BYPASS.set(true);
            try {
                return invocableMethod.invoke(proxy, args);
            }
            catch (InvocationTargetException invocationTargetException) {
                Throwable targetException = invocationTargetException.getTargetException();
                if (targetException instanceof Exception exception) {
                    throw exception;
                }
                if (targetException instanceof Error error) {
                    throw error;
                }
                throw new IllegalStateException(targetException);
            }
            finally {
                CACHE_BYPASS.remove();
            }
        };
    }

}
