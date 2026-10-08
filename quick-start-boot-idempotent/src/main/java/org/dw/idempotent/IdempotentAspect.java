package org.dw.idempotent;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.Assert;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.reactivestreams.Publisher;

@Aspect
final class IdempotentAspect implements Ordered {

    private final IdempotentOperations operations;

    private final Environment environment;

    private final int order;

    private final BeanFactory beanFactory;

    IdempotentAspect(IdempotentOperations operations, Environment environment, int order, BeanFactory beanFactory) {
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
    public Object invoke(ProceedingJoinPoint point, Idempotent rule) throws Throwable {
        Class<?> type = AopUtils
            .getMostSpecificMethod(((MethodSignature) point.getSignature()).getMethod(), point.getTarget().getClass())
            .getReturnType();
        Assert.isTrue(!CompletionStage.class.isAssignableFrom(type) && !Future.class.isAssignableFrom(type)
                && !Publisher.class.isAssignableFrom(type), "Idempotent method must complete synchronously");
        return operations.execute(
                new IdempotentRequest(environment.resolveRequiredPlaceholders(rule.resource()),
                        MethodRuleSupport.key(point, environment.resolveRequiredPlaceholders(rule.key()), beanFactory),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.processingTimeout())),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.retention()))),
                point::proceed);
    }

}
