package org.dw.cache.core.metadata;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

/**
 * 注解元数据解析器。
 * <p>
 * 负责把注解与类级默认配置合并成统一 `CacheOperationDescriptor`，
 * 并缓存解析结果，避免每次方法调用都反射解析注解。
 */
public class CacheMetadataResolver {

    private final Map<Method, CacheOperationDescriptor> cacheables = new ConcurrentHashMap<>();
    private final Map<Method, CacheOperationDescriptor> puts = new ConcurrentHashMap<>();
    private final Map<Method, CacheOperationDescriptor> evicts = new ConcurrentHashMap<>();

    public CacheOperationDescriptor resolveCacheable(Method method) {
        return cacheables.computeIfAbsent(method, this::buildCacheable);
    }

    public CacheOperationDescriptor resolvePut(Method method) {
        return puts.computeIfAbsent(method, this::buildPut);
    }

    public CacheOperationDescriptor resolveEvict(Method method) {
        return evicts.computeIfAbsent(method, this::buildEvict);
    }

    private CacheOperationDescriptor buildCacheable(Method method) {
        QuickCacheable annotation = AnnotatedElementUtils.findMergedAnnotation(method, QuickCacheable.class);
        if (annotation == null) {
            throw new CacheConfigurationException("方法未声明 @QuickCacheable",
                    null, Map.of("method", method.toGenericString()));
        }
        QuickCacheConfig classConfig = AnnotatedElementUtils.findMergedAnnotation(method.getDeclaringClass(), QuickCacheConfig.class);
        return buildDescriptor(method, annotation.cacheName(), annotation.key(), annotation.policy(),
                annotation.condition(), annotation.unless(), classConfig, QuickCacheOperationType.CACHEABLE);
    }

    private CacheOperationDescriptor buildPut(Method method) {
        QuickCachePut annotation = AnnotatedElementUtils.findMergedAnnotation(method, QuickCachePut.class);
        if (annotation == null) {
            throw new CacheConfigurationException("方法未声明 @QuickCachePut",
                    null, Map.of("method", method.toGenericString()));
        }
        QuickCacheConfig classConfig = AnnotatedElementUtils.findMergedAnnotation(method.getDeclaringClass(), QuickCacheConfig.class);
        return buildDescriptor(method, annotation.cacheName(), annotation.key(), annotation.policy(),
                annotation.condition(), "", classConfig, QuickCacheOperationType.PUT);
    }

    private CacheOperationDescriptor buildEvict(Method method) {
        QuickCacheEvict annotation = AnnotatedElementUtils.findMergedAnnotation(method, QuickCacheEvict.class);
        if (annotation == null) {
            throw new CacheConfigurationException("方法未声明 @QuickCacheEvict",
                    null, Map.of("method", method.toGenericString()));
        }
        QuickCacheConfig classConfig = AnnotatedElementUtils.findMergedAnnotation(method.getDeclaringClass(), QuickCacheConfig.class);
        return buildDescriptor(method, annotation.cacheName(), annotation.key(), annotation.policy(),
                annotation.condition(), "", classConfig, QuickCacheOperationType.EVICT);
    }

    private CacheOperationDescriptor buildDescriptor(Method method,
                                                     String cacheName,
                                                     String keyExpression,
                                                     String policyName,
                                                     String conditionExpression,
                                                     String unlessExpression,
                                                     QuickCacheConfig classConfig,
                                                     QuickCacheOperationType operationType) {
        String resolvedCacheName = (cacheName == null || cacheName.isBlank())
                ? classConfig != null ? classConfig.cacheName() : ""
                : cacheName;
        String resolvedPolicy = (policyName == null || policyName.isBlank())
                ? classConfig != null ? classConfig.policy() : ""
                : policyName;
        if (resolvedCacheName == null || resolvedCacheName.isBlank()) {
            throw new CacheConfigurationException("未配置 cacheName",
                    null, Map.of("method", method.toGenericString()));
        }
        // 返回类型会直接决定后续走同步、CompletionStage 还是 Mono 缓存执行链。
        CacheOperationDescriptor.ReturnStyle returnStyle = resolveReturnStyle(method);
        Class<?> valueType = resolveValueType(method, returnStyle);
        return new CacheOperationDescriptor(operationType, resolvedCacheName, keyExpression, resolvedPolicy,
                conditionExpression, unlessExpression, method, returnStyle, valueType);
    }

    private CacheOperationDescriptor.ReturnStyle resolveReturnStyle(Method method) {
        ClassLoader classLoader = method.getDeclaringClass().getClassLoader();
        Class<?> returnType = method.getReturnType();
        if (ClassUtils.isPresent("reactor.core.publisher.Flux", classLoader)
                && ClassUtils.resolveClassName("reactor.core.publisher.Flux", classLoader).isAssignableFrom(returnType)) {
            return CacheOperationDescriptor.ReturnStyle.FLUX;
        }
        if (ClassUtils.isPresent("reactor.core.publisher.Mono", classLoader)
                && ClassUtils.resolveClassName("reactor.core.publisher.Mono", classLoader).isAssignableFrom(returnType)) {
            return CacheOperationDescriptor.ReturnStyle.MONO;
        }
        if (CompletionStage.class.isAssignableFrom(returnType)) {
            return CacheOperationDescriptor.ReturnStyle.COMPLETION_STAGE;
        }
        return CacheOperationDescriptor.ReturnStyle.SYNC;
    }

    private Class<?> resolveValueType(Method method, CacheOperationDescriptor.ReturnStyle returnStyle) {
        if (returnStyle == CacheOperationDescriptor.ReturnStyle.SYNC) {
            return method.getReturnType() == void.class ? Object.class : method.getReturnType();
        }
        ResolvableType resolvableType = ResolvableType.forMethodReturnType(method);
        Class<?> generic = resolvableType.getGeneric(0).resolve();
        return generic == null ? Object.class : generic;
    }
}
