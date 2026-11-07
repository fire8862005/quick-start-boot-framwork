package org.dw.idempotent;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.boot.convert.DurationStyle;
import java.lang.reflect.Method;
import quick.start.boot.core.aop.AbstractAnnotationValidator;
import quick.start.boot.core.aop.MethodKeySupport;

/** 校验 Bean 元数据，不调用解析器或 SpEL 表达式，不提前创建懒加载/请求作用域 Bean。 */
final class IdempotentAnnotationValidator extends AbstractAnnotationValidator<Idempotent> {

    private final Environment environment;

    IdempotentAnnotationValidator(ConfigurableListableBeanFactory beanFactory, Environment environment) {
        super(Idempotent.class, beanFactory);
        this.environment = environment;
    }

    @Override
    protected void validate(String beanName, Class<?> targetClass, Object instance, Method method, Idempotent rule) {
        try {
            MethodKeySupport.validate(environment.resolveRequiredPlaceholders(rule.key()), rule.keyResolver(),
                    IdempotentKeyResolver.class, beanFactory(), true, "Idempotent requires key or keyResolver");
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

}
