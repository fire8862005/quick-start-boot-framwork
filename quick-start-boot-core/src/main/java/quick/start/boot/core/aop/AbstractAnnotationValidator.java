package quick.start.boot.core.aop;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.annotation.Annotation;
import java.util.Arrays;
import org.springframework.aop.config.AopConfigUtils;
import org.springframework.aop.framework.ProxyConfig;
import org.springframework.aop.framework.autoproxy.AutoProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.MethodIntrospector.MetadataLookup;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;

public abstract class AbstractAnnotationValidator<A extends Annotation> implements SmartInitializingSingleton {

    private final ConfigurableListableBeanFactory beanFactory;

    private final Class<A> annotationType;

    protected AbstractAnnotationValidator(Class<A> annotationType, ConfigurableListableBeanFactory beanFactory) {
        this.annotationType = annotationType;
        this.beanFactory = beanFactory;
    }

    @Override
    public final void afterSingletonsInstantiated() {
        for (String name : beanFactory.getBeanDefinitionNames()) {
            if (org.springframework.aop.scope.ScopedProxyUtils.isScopedTarget(name)) {
                continue;
            }
            Object singleton = beanFactory.getSingleton(name);
            Class<?> type = beanFactory.getType(name, false);
            if (singleton != null && !(singleton instanceof FactoryBean<?>)) {
                type = AopUtils.getTargetClass(singleton);
            }
            validateKnownType(name, type, singleton);
        }
    }

    private void validateKnownType(String beanName, Class<?> type, Object singleton) {
        if (type == null) {
            return;
        }
        Class<?> targetClass = ClassUtils.getUserClass(type);
        var rules = MethodIntrospector.selectMethods(targetClass,
                (MetadataLookup<A>) method -> MethodKeySupport.annotation(method, targetClass, annotationType));
        Object instance = singleton instanceof FactoryBean<?> ? null : singleton;
        rules.forEach((method, rule) -> validate(beanName, targetClass, instance, method, rule));
    }

    protected final ConfigurableListableBeanFactory beanFactory() {
        return beanFactory;
    }

    protected final void validateProxyability(String beanName, Class<?> targetClass, Object instance, Method method) {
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
            validateJdkProxyMethod(targetClass, instance, method);
        }
        else {
            validateCglibMethod(targetClass, method);
        }
    }

    private void validateJdkProxyMethod(Class<?> targetClass, Object instance, Method method) {
        Class<?>[] interfaces = instance != null ? instance.getClass().getInterfaces()
                : ClassUtils.getAllInterfacesForClass(targetClass);
        boolean exposed = Arrays.stream(interfaces)
            .flatMap(type -> Arrays.stream(type.getMethods()))
            .anyMatch(candidate -> AopUtils.getMostSpecificMethod(candidate, targetClass).equals(method));
        Assert.isTrue(exposed, "Annotated method must be exposed by the JDK proxy interfaces");
    }

    private void validateCglibMethod(Class<?> targetClass, Method method) {
        Assert.isTrue(!Modifier.isFinal(method.getModifiers()) && !Modifier.isFinal(targetClass.getModifiers()),
                "CGLIB cannot intercept final methods or classes");
    }

    protected abstract void validate(String beanName, Class<?> targetClass, Object instance, Method method, A rule);

}
