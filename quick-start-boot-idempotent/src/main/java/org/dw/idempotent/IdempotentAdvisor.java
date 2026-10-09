package org.dw.idempotent;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInvocation;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.Pointcut;
import org.springframework.aop.support.AbstractPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.Assert;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.reactivestreams.Publisher;

/** 匹配与执行复用相同的注解查找规则，支持接口和实现方法。 */
final class IdempotentAdvisor extends AbstractPointcutAdvisor {

    private final Pointcut pointcut = new StaticMethodMatcherPointcut() {
        @Override
        public boolean matches(java.lang.reflect.Method method, Class<?> targetClass) {
            return MethodRuleSupport.annotation(method, targetClass) != null;
        }
    };

    private final IdempotentOperations operations;

    private final Environment environment;

    private final int order;

    private final BeanFactory beanFactory;

    IdempotentAdvisor(IdempotentOperations operations, Environment environment, int order, BeanFactory beanFactory) {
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
        Idempotent rule = MethodRuleSupport.annotation(point.getMethod(), point.getThis().getClass());
        Class<?> type = AopUtils.getMostSpecificMethod(point.getMethod(), point.getThis().getClass()).getReturnType();
        Assert.isTrue(!CompletionStage.class.isAssignableFrom(type) && !Future.class.isAssignableFrom(type)
                && !Publisher.class.isAssignableFrom(type), "Idempotent method must complete synchronously");
        return operations.execute(
                new IdempotentRequest(environment.resolveRequiredPlaceholders(rule.resource()),
                        MethodRuleSupport.resolve(point, environment.resolveRequiredPlaceholders(rule.key()),
                                rule.keyResolver(), beanFactory),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.processingTimeout())),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.retention()))),
                point::proceed);
    }

}
