package org.dw.reliablemessage.core.listener;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.util.ReflectionUtils;

/**
 * 注解方法监听器调用器。
 */
public class AnnotatedMethodListenerInvoker implements ListenerInvoker {

    private final ApplicationContext applicationContext;

    private final String beanName;

    private final String methodName;

    private final Class<?>[] parameterTypes;

    public AnnotatedMethodListenerInvoker(ApplicationContext applicationContext, String beanName, Method method) {
        this.applicationContext = applicationContext;
        this.beanName = beanName;
        this.methodName = method.getName();
        this.parameterTypes = method.getParameterTypes();
    }

    @Override
    public void invoke(ReliableMessage<?> message) throws Exception {
        Object bean = applicationContext.getBean(beanName);
        Method method = resolveInvocableMethod(bean);
        try {
            if (parameterTypes.length == 1) {
                if (ReliableMessage.class.isAssignableFrom(parameterTypes[0])) {
                    method.invoke(bean, message);
                    return;
                }
                method.invoke(bean, message.getPayload());
                return;
            }
            if (parameterTypes.length == 2) {
                method.invoke(bean, message.getPayload(), message);
                return;
            }
            throw new IllegalStateException("监听方法参数数量不合法: " + method);
        }
        catch (InvocationTargetException targetException) {
            Throwable target = targetException.getTargetException();
            if (target instanceof Exception exception) {
                throw exception;
            }
            throw targetException;
        }
    }

    private Method resolveInvocableMethod(Object bean) {
        Class<?> targetClass = AopUtils.getTargetClass(bean);
        Method targetMethod = ReflectionUtils.findMethod(targetClass, methodName, parameterTypes);
        if (targetMethod == null) {
            throw new IllegalStateException("未找到监听方法: " + beanName + "#" + methodName);
        }
        Method invocableMethod = AopUtils.selectInvocableMethod(targetMethod, bean.getClass());
        invocableMethod.setAccessible(true);
        return invocableMethod;
    }

}
