package org.dw.idempotent;

import java.lang.reflect.Method;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.aop.framework.ProxyConfig;
import org.springframework.aop.framework.autoproxy.AutoProxyUtils;
import org.springframework.aop.config.AopConfigUtils;
import org.springframework.util.Assert;
import java.lang.reflect.Modifier;
import org.springframework.core.env.Environment;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.util.ClassUtils;

/** 校验 Bean 元数据，不调用解析器或 SpEL 表达式，不提前创建懒加载/请求作用域 Bean。 */
final class IdempotentAnnotationValidator implements SmartInitializingSingleton {

    private final ConfigurableListableBeanFactory beanFactory;

    private final Environment environment;

    IdempotentAnnotationValidator(ConfigurableListableBeanFactory beanFactory, Environment environment) {
        this.beanFactory = beanFactory;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        for (String name : beanFactory.getBeanDefinitionNames()) {
            if (org.springframework.aop.scope.ScopedProxyUtils.isScopedTarget(name)) {
                continue;
            }
            Class<?> type = beanFactory.getType(name, false);
            Object singleton = beanFactory.getSingleton(name);
            if (singleton != null && !(singleton instanceof FactoryBean<?>)) {
                type = AopUtils.getTargetClass(singleton);
            }
            if (type == null) {
                continue;
            }
            Class<?> targetClass = ClassUtils.getUserClass(type);
            var rules = MethodIntrospector.selectMethods(targetClass,
                    (MethodIntrospector.MetadataLookup<Idempotent>) method -> MethodRuleSupport.annotation(method,
                            targetClass));
            Object instance = singleton instanceof FactoryBean<?> ? null : singleton;
            rules.forEach((method, rule) -> validate(name, targetClass, instance, method, rule));
        }
    }

    private void validate(String beanName, Class<?> targetClass, Object instance, Method method, Idempotent rule) {
        try {
            MethodRuleSupport.validate(environment.resolveRequiredPlaceholders(rule.key()), rule.keyResolver(),
                    beanFactory);
            validateProxyability(beanName, targetClass, instance, method);
            new IdempotentRequest(environment.resolveRequiredPlaceholders(rule.resource()), "validation",
                    DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.processingTimeout())),
                    DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.retention())));
        }
        catch (RuntimeException exception) {
            throw new IllegalStateException(
                    "Invalid @Idempotent on " + method.toGenericString() + ": " + exception.getMessage(), exception);
        }
    }

    private void validateProxyability(String beanName, Class<?> targetClass, Object instance, Method method) {
        Assert.isTrue(!Modifier.isStatic(method.getModifiers()) && !Modifier.isPrivate(method.getModifiers()),
                "Annotated method must not be static or private");
        boolean jdkProxy;
        if (instance != null) {
            Assert.isTrue(AopUtils.isAopProxy(instance), "Annotated bean requires an active Spring AOP proxy");
            jdkProxy = AopUtils.isJdkDynamicProxy(instance);
        }
        else {
            Object creator = beanFactory.getSingleton(AopConfigUtils.AUTO_PROXY_CREATOR_BEAN_NAME);
            Assert.isTrue(creator instanceof ProxyConfig, "Annotated bean requires Spring AOP auto-proxying");
            boolean preserveTargetClass = Boolean.TRUE.equals(beanFactory.getBeanDefinition(beanName)
                .getAttribute(AutoProxyUtils.PRESERVE_TARGET_CLASS_ATTRIBUTE));
            jdkProxy = !((ProxyConfig) creator).isProxyTargetClass() && !preserveTargetClass
                    && ClassUtils.getAllInterfacesForClass(targetClass).length > 0;
        }
        if (jdkProxy) {
            Class<?>[] interfaces = instance != null ? instance.getClass().getInterfaces()
                    : ClassUtils.getAllInterfacesForClass(targetClass);
            boolean exposed = java.util.Arrays.stream(interfaces)
                .flatMap(type -> java.util.Arrays.stream(type.getMethods()))
                .anyMatch(candidate -> AopUtils.getMostSpecificMethod(candidate, targetClass).equals(method));
            Assert.isTrue(exposed, "Annotated method must be exposed by the JDK proxy interfaces");
        }
        else {
            Assert.isTrue(!Modifier.isFinal(method.getModifiers()) && !Modifier.isFinal(targetClass.getModifiers()),
                    "CGLIB cannot intercept final methods or classes");
        }
    }

}
