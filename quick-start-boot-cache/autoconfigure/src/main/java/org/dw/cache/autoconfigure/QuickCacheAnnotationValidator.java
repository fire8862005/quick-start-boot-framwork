package org.dw.cache.autoconfigure;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

/**
 * 启动期缓存注解校验器（仅依赖 core 接口，不直接引用任何可选技术栈类型）。
 */
public class QuickCacheAnnotationValidator implements SmartInitializingSingleton {

    private final ConfigurableListableBeanFactory beanFactory;

    private final CacheMetadataResolver cacheMetadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final List<CacheInvocationAdapter> adapters;

    private final CachePolicyResolver policyResolver;

    public QuickCacheAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
            CacheMetadataResolver cacheMetadataResolver, SpelValueEvaluator valueEvaluator,
            List<CacheInvocationAdapter> adapters, CachePolicyResolver policyResolver) {
        this.beanFactory = beanFactory;
        this.cacheMetadataResolver = cacheMetadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.adapters = List.copyOf(adapters);
        this.policyResolver = policyResolver;
    }

    @Override
    public void afterSingletonsInstantiated() {
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            Class<?> targetClass = beanFactory.getType(beanName, false);
            if (targetClass == null) {
                continue;
            }
            targetClass = ClassUtils.getUserClass(targetClass);
            ReflectionUtils.doWithMethods(targetClass, this::validateMethod, this::isQuickCacheMethod);
        }
    }

    private boolean isQuickCacheMethod(Method method) {
        return method.isAnnotationPresent(QuickCacheable.class) || method.isAnnotationPresent(QuickCachePut.class)
                || method.isAnnotationPresent(QuickCacheEvict.class);
    }

    private void validateMethod(Method method) {
        CacheOperationDescriptor descriptor;
        if (method.isAnnotationPresent(QuickCacheable.class)) {
            descriptor = cacheMetadataResolver.resolveCacheable(method);
        }
        else if (method.isAnnotationPresent(QuickCachePut.class)) {
            descriptor = cacheMetadataResolver.resolvePut(method);
        }
        else {
            descriptor = cacheMetadataResolver.resolveEvict(method);
        }
        if (descriptor.returnStyle() == CacheOperationDescriptor.ReturnStyle.FLUX) {
            throw new CacheConfigurationException("QuickCache 不支持 Flux 返回类型", null,
                    Map.of("method", method.toGenericString()));
        }
        if (descriptor.returnStyle() == CacheOperationDescriptor.ReturnStyle.MONO
                && !method.getReturnType().getName().equals("reactor.core.publisher.Mono")) {
            throw new CacheConfigurationException(
                    "QuickCache 响应式缓存方法仅支持声明返回 reactor.core.publisher.Mono，不支持自定义 Mono 子类", null,
                    Map.of("method", method.toGenericString(), "returnType", method.getReturnType().getName()));
        }
        List<CacheInvocationAdapter> matched = adapters.stream().filter(adapter -> adapter.supports(method)).toList();
        if (matched.size() != 1) {
            throw new CacheConfigurationException("缓存方法必须且只能匹配一个执行适配器", null,
                    Map.of("method", method.toGenericString(), "matched", matched.size()));
        }
        valueEvaluator.validate(descriptor);
        if (policyResolver != null) {
            CachePolicyDefinition policy = policyResolver.resolve(descriptor.policyName());
            matched.get(0).validate(descriptor, policy);
        }
    }

}
