package quick.start.boot.core.aop;

import java.lang.reflect.Method;
import java.lang.annotation.Annotation;
import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Pointcut;
import org.springframework.aop.support.AbstractPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;

public abstract class AbstractAnnotationAdvisor extends AbstractPointcutAdvisor {

    private final Pointcut pointcut = new StaticMethodMatcherPointcut() {
        @Override
        public boolean matches(Method method, Class<?> targetClass) {
            return MethodKeySupport.annotation(method, targetClass, annotationType) != null;
        }
    };

    private final int order;

    private final Class<? extends Annotation> annotationType;

    protected AbstractAnnotationAdvisor(Class<? extends Annotation> annotationType, int order) {
        this.annotationType = annotationType;
        this.order = order;
    }

    @Override
    public final int getOrder() {
        return order;
    }

    @Override
    public final Pointcut getPointcut() {
        return pointcut;
    }

    @Override
    public final Advice getAdvice() {
        return (MethodInterceptor) this::invoke;
    }

    protected abstract Object invoke(MethodInvocation invocation) throws Throwable;

}
