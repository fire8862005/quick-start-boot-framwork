package org.dw.ratelimit;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInvocation;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.Pointcut;
import org.springframework.aop.support.AbstractPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;

/** 匹配与执行复用相同的注解查找规则，支持接口和实现方法。 */
final class RateLimitAdvisor extends AbstractPointcutAdvisor {

    private final Pointcut pointcut = new StaticMethodMatcherPointcut() {
        @Override
        public boolean matches(java.lang.reflect.Method method, Class<?> targetClass) {
            return MethodRuleSupport.annotation(method, targetClass) != null;
        }
    };

    private final RateLimitOperations operations;

    private final Environment environment;

    private final int order;

    private final BeanFactory beanFactory;

    RateLimitAdvisor(RateLimitOperations operations, Environment environment, int order, BeanFactory beanFactory) {
        this.operations = operations;
        this.environment = environment;
        this.order = order;
        this.beanFactory = beanFactory;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public Pointcut getPointcut() {
        return pointcut;
    }

    @Override
    public Advice getAdvice() {
        return (MethodInterceptor) this::invoke;
    }

    private Object invoke(MethodInvocation point) throws Throwable {
        RateLimit rule = MethodRuleSupport.annotation(point.getMethod(), point.getThis().getClass());
        String resource = environment.resolveRequiredPlaceholders(rule.resource());
        String key = MethodRuleSupport.resolve(point, environment.resolveRequiredPlaceholders(rule.key()),
                rule.keyResolver(), beanFactory);
        RateLimitResult result = operations.acquire(new RateLimitRequest(resource, key,
                Long.parseLong(environment.resolveRequiredPlaceholders(rule.limit())),
                DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.window()))));
        if (!result.allowed()) {
            throw new RateLimitExceededException(resource, result);
        }
        return point.proceed();
    }

}
