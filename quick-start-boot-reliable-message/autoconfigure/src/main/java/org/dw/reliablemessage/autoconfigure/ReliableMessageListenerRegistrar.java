package org.dw.reliablemessage.autoconfigure;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.listener.ListenerMode;
import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.listener.ReliableMessageListener;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.listener.AnnotatedMethodListenerInvoker;
import org.dw.reliablemessage.core.listener.HandlerBeanListenerInvoker;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.ResolvableType;
import org.springframework.util.ReflectionUtils;

/**
 * 监听器注册器。
 */
public class ReliableMessageListenerRegistrar implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private volatile ListenerRegistry listenerRegistry = new ListenerRegistry(List.of());

    public ReliableMessageListenerRegistrar(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        this.listenerRegistry = new ListenerRegistry(collectRegisteredListeners());
    }

    public ListenerRegistry getListenerRegistry() {
        return listenerRegistry;
    }

    private List<RegisteredListener> collectRegisteredListeners() {
        List<RegisteredListener> listeners = new ArrayList<>();
        listeners.addAll(scanAnnotatedMethods());
        listeners.addAll(scanHandlerBeans());
        return listeners;
    }

    private List<RegisteredListener> scanAnnotatedMethods() {
        List<RegisteredListener> listeners = new ArrayList<>();
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Class<?> beanType = applicationContext.getType(beanName);
            if (beanType == null || !hasAnnotatedListenerMethod(beanType)) {
                continue;
            }
            Class<?> targetClass = beanType;
            ReflectionUtils.doWithMethods(targetClass, method -> {
                ReliableMessageListener annotation = AnnotatedElementUtils.findMergedAnnotation(method, ReliableMessageListener.class);
                if (annotation == null) {
                    return;
                }
                Class<?> payloadType = resolvePayloadType(method, annotation);
                validateMethodSignature(method, payloadType);
                String id = annotation.id().isBlank()
                        ? beanName + "#" + method.getName() + "(" + annotation.topic() + "," + annotation.group() + ")"
                        : annotation.id();
                ListenerDefinition definition = ListenerDefinition.forAnnotatedMethod(beanName, method.getName(), payloadType)
                        .id(id)
                        .topic(annotation.topic())
                        .group(annotation.group())
                        .concurrency(annotation.concurrency())
                        .timeout(Duration.ofMillis(annotation.timeoutMs()))
                        .build();
                listeners.add(new RegisteredListener(definition,
                        new AnnotatedMethodListenerInvoker(applicationContext, beanName, method)));
            });
        }
        return listeners;
    }

    private List<RegisteredListener> scanHandlerBeans() {
        List<RegisteredListener> listeners = new ArrayList<>();
        Map<String, ListenerDefinition> definitions = applicationContext.getBeansOfType(ListenerDefinition.class);
        for (ListenerDefinition definition : definitions.values()) {
            if (definition.getMode() != ListenerMode.HANDLER_BEAN) {
                continue;
            }
            Class<?> handlerType = applicationContext.getType(definition.getBeanName());
            if (handlerType == null || !ReliableMessageHandler.class.isAssignableFrom(handlerType)) {
                throw new ReliableMessageConfigurationException("接口模式监听器未找到处理器 Bean: " + definition.getBeanName());
            }
            validateHandlerPayloadType(definition, handlerType);
            listeners.add(new RegisteredListener(definition,
                    new HandlerBeanListenerInvoker(applicationContext, definition.getBeanName())));
        }
        return listeners;
    }

    private boolean hasAnnotatedListenerMethod(Class<?> beanType) {
        final boolean[] found = {false};
        ReflectionUtils.doWithMethods(beanType, method -> {
            if (AnnotatedElementUtils.hasAnnotation(method, ReliableMessageListener.class)) {
                found[0] = true;
            }
        });
        return found[0];
    }

    private Class<?> resolvePayloadType(Method method, ReliableMessageListener annotation) {
        if (annotation.payloadType() != Object.class) {
            return annotation.payloadType();
        }
        Class<?>[] parameterTypes = method.getParameterTypes();
        if (parameterTypes.length == 1 && !ReliableMessage.class.isAssignableFrom(parameterTypes[0])) {
            return parameterTypes[0];
        }
        if (parameterTypes.length == 2) {
            return parameterTypes[0];
        }
        throw new ReliableMessageConfigurationException("无法推断监听方法的 payloadType: " + method);
    }

    private void validateMethodSignature(Method method, Class<?> payloadType) {
        Class<?>[] parameterTypes = method.getParameterTypes();
        if (parameterTypes.length == 1) {
            if (ReliableMessage.class.isAssignableFrom(parameterTypes[0]) || parameterTypes[0].isAssignableFrom(payloadType)) {
                return;
            }
            throw new ReliableMessageConfigurationException("监听方法单参数类型与 payloadType 不匹配: " + method);
        }
        if (parameterTypes.length == 2
                && parameterTypes[0].isAssignableFrom(payloadType)
                && ReliableMessage.class.isAssignableFrom(parameterTypes[1])) {
            return;
        }
        throw new ReliableMessageConfigurationException("监听方法签名不合法，只支持 (payload) 或 (payload, message) 或 (message): " + method);
    }

    private void validateHandlerPayloadType(ListenerDefinition definition, Class<?> handlerType) {
        Class<?> resolvedPayloadType = ResolvableType.forClass(handlerType)
                .as(ReliableMessageHandler.class)
                .getGeneric(0)
                .resolve();
        if (resolvedPayloadType == null) {
            return;
        }
        if (!resolvedPayloadType.isAssignableFrom(definition.getPayloadType())) {
            throw new ReliableMessageConfigurationException("接口模式监听器 payloadType 与处理器泛型不匹配: "
                    + definition.getId()
                    + "，定义 payloadType="
                    + definition.getPayloadType().getName()
                    + "，处理器泛型="
                    + resolvedPayloadType.getName());
        }
    }
}
