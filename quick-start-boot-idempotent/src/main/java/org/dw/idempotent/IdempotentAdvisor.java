package org.dw.idempotent;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.Assert;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.reactivestreams.Publisher;
import quick.start.boot.core.aop.AbstractAnnotationAdvisor;
import quick.start.boot.core.aop.MethodKeySupport;

/** 匹配与执行复用相同的注解查找规则，支持接口和实现方法。 */
final class IdempotentAdvisor extends AbstractAnnotationAdvisor {

    private final IdempotentOperations operations;

    private final Environment environment;

    private final BeanFactory beanFactory;

    IdempotentAdvisor(IdempotentOperations operations, Environment environment, int order, BeanFactory beanFactory) {
        super(Idempotent.class, order);
        this.operations = operations;
        this.environment = environment;
        this.beanFactory = beanFactory;
    }

    @Override
    protected Object invoke(MethodInvocation point) throws Throwable {
        Idempotent rule = MethodKeySupport.annotation(point.getMethod(), point.getThis().getClass(), Idempotent.class);
        Class<?> type = AopUtils.getMostSpecificMethod(point.getMethod(), point.getThis().getClass()).getReturnType();
        Assert.isTrue(!CompletionStage.class.isAssignableFrom(type) && !Future.class.isAssignableFrom(type)
                && !Publisher.class.isAssignableFrom(type), "Idempotent method must complete synchronously");
        return operations.execute(
                new IdempotentRequest(environment.resolveRequiredPlaceholders(rule.resource()),
                        MethodKeySupport.resolve(point, environment.resolveRequiredPlaceholders(rule.key()),
                                rule.keyResolver() != IdempotentKeyResolver.class,
                                () -> MethodKeySupport.resolveBean(point, rule.keyResolver(), beanFactory,
                                        KeyResolutionContext::new, IdempotentKeyResolver::resolve),
                                true, "Idempotent requires key or keyResolver", beanFactory),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.processingTimeout())),
                        DurationStyle.detectAndParse(environment.resolveRequiredPlaceholders(rule.retention()))),
                point::proceed);
    }

}
