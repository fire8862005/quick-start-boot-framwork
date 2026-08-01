package org.dw.cache.autoconfigure;

import java.lang.reflect.Method;

import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.metadata.CacheOperationDescriptor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

/**
 * 启动期缓存注解校验器。
 */
public class QuickCacheAnnotationValidator implements SmartInitializingSingleton {

    private final ConfigurableListableBeanFactory beanFactory;

    private final CacheMetadataResolver cacheMetadataResolver;

    private final SpelValueEvaluator valueEvaluator;

    private final java.util.List<CacheInvocationAdapter> adapters;

    public QuickCacheAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
            CacheMetadataResolver cacheMetadataResolver, SpelValueEvaluator valueEvaluator,
            java.util.List<CacheInvocationAdapter> adapters) {
        this.beanFactory = beanFactory;
        this.cacheMetadataResolver = cacheMetadataResolver;
        this.valueEvaluator = valueEvaluator;
        this.adapters = java.util.List.copyOf(adapters);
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
                    java.util.Map.of("method", method.toGenericString()));
        }
        long matched = adapters.stream().filter(adapter -> adapter.supports(method)).count();
        if (matched != 1) {
            throw new CacheConfigurationException("缓存方法必须且只能匹配一个执行适配器", null,
                    java.util.Map.of("method", method.toGenericString(), "matched", matched));
        }
        valueEvaluator.validate(descriptor);
    }

}
