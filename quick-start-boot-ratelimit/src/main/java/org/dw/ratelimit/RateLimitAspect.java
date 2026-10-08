package org.dw.ratelimit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;

@Aspect
final class RateLimitAspect implements Ordered {

    private final RateLimitOperations operations;

    private final Environment environment;

    private final int order;

    private final BeanFactory beanFactory;

    RateLimitAspect(RateLimitOperations operations, Environment environment, int order, BeanFactory beanFactory) {
        this.operations = operations;
        this.environment = environment;
        this.order = order;
        this.beanFactory = beanFactory;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Around("@annotation(rule)")
    public Object invoke(ProceedingJoinPoint point, RateLimit rule) throws Throwable {
        String resource = environment.resolveRequiredPlaceholders(rule.resource());
        String key = rule.key().isBlank() ? ""
                : MethodRuleSupport.key(point, environment.resolveRequiredPlaceholders(rule.key()), beanFactory);
        RateLimitResult result = operations.acquire(new RateLimitRequest(resource, key,
                Long.parseLong(environment.resolveRequiredPlaceholders(rule.limit())),
                DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.window()))));
        if (!result.allowed()) {
            throw new RateLimitExceededException(resource, result);
        }
        return point.proceed();
    }

}
