package org.dw.ratelimit;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.boot.convert.DurationStyle;
import java.lang.reflect.Method;
import quick.start.boot.core.aop.AbstractAnnotationValidator;
import quick.start.boot.core.aop.MethodKeySupport;

/** 校验 Bean 元数据，不调用解析器或 SpEL 表达式，不提前创建懒加载/请求作用域 Bean。 */
final class RateLimitAnnotationValidator extends AbstractAnnotationValidator<RateLimit> {

    private final Environment environment;

    RateLimitAnnotationValidator(ConfigurableListableBeanFactory beanFactory, Environment environment) {
        super(RateLimit.class, beanFactory);
        this.environment = environment;
    }

    @Override
    protected void validate(String beanName, Class<?> targetClass, Object instance, Method method, RateLimit rule) {
        try {
            MethodKeySupport.validate(environment.resolveRequiredPlaceholders(rule.key()), rule.keyResolver(),
                    RateLimitKeyResolver.class, beanFactory(), false, "RateLimit requires key or keyResolver");
            validateProxyability(beanName, targetClass, instance, method);
            new RateLimitRequest(environment.resolveRequiredPlaceholders(rule.resource()), "",
                    Long.parseLong(environment.resolveRequiredPlaceholders(rule.limit())),
                    DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.window())));
        }
        catch (RuntimeException exception) {
            throw new IllegalStateException(
                    "Invalid @RateLimit on " + method.toGenericString() + ": " + exception.getMessage(), exception);
        }
    }

}
