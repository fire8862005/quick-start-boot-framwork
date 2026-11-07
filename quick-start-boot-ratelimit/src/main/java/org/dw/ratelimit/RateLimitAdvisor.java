package org.dw.ratelimit;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;
import quick.start.boot.core.aop.AbstractAnnotationAdvisor;
import quick.start.boot.core.aop.MethodKeySupport;

/** 匹配与执行复用相同的注解查找规则，支持接口和实现方法。 */
final class RateLimitAdvisor extends AbstractAnnotationAdvisor {

    private final RateLimitOperations operations;

    private final Environment environment;

    private final BeanFactory beanFactory;

    RateLimitAdvisor(RateLimitOperations operations, Environment environment, int order, BeanFactory beanFactory) {
        super(RateLimit.class, order);
        this.operations = operations;
        this.environment = environment;
        this.beanFactory = beanFactory;
    }

    @Override
    protected Object invoke(MethodInvocation point) throws Throwable {
        RateLimit rule = MethodKeySupport.annotation(point.getMethod(), point.getThis().getClass(), RateLimit.class);
        String resource = environment.resolveRequiredPlaceholders(rule.resource());
        String expression = environment.resolveRequiredPlaceholders(rule.key());
        String key = MethodKeySupport
            .resolve(point, expression, rule.keyResolver() != RateLimitKeyResolver.class,
                    () -> MethodKeySupport.resolveBean(point, rule.keyResolver(), beanFactory,
                            KeyResolutionContext::new, RateLimitKeyResolver::resolve),
                    false, "RateLimit requires key or keyResolver", beanFactory);
        RateLimitResult result = operations.acquire(new RateLimitRequest(resource, key,
                Long.parseLong(environment.resolveRequiredPlaceholders(rule.limit())),
                DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.window()))));
        if (!result.allowed()) {
            throw new RateLimitExceededException(resource, result);
        }
        return point.proceed();
    }

}
