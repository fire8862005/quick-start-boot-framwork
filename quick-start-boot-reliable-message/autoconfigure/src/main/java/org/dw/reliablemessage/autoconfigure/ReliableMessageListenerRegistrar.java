package org.dw.reliablemessage.autoconfigure;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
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
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ReflectionUtils;

/**
 * 监听器注册器。
 * <p>
 * 注解与接口模式最终都会收敛成 Kafka 监听绑定定义，但业务主路径始终只暴露逻辑订阅名。
 */
public class ReliableMessageListenerRegistrar implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ReliableMessageProperties properties;
    private final ReliableMessageSubscriptionResolver subscriptionResolver;
    private volatile ListenerRegistry listenerRegistry = new ListenerRegistry(List.of());

    public ReliableMessageListenerRegistrar(ApplicationContext applicationContext,
                                            ReliableMessageProperties properties,
                                            ReliableMessageSubscriptionResolver subscriptionResolver) {
        this.applicationContext = applicationContext;
        this.properties = properties;
        this.subscriptionResolver = subscriptionResolver;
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
            ReflectionUtils.doWithMethods(beanType, method -> {
                ReliableMessageListener annotation = AnnotatedElementUtils.findMergedAnnotation(method, ReliableMessageListener.class);
                if (annotation == null) {
                    return;
                }
                Class<?> payloadType = resolvePayloadType(method, annotation);
                validateMethodSignature(method, payloadType);
                String subscriptionName = resolveText(annotation.subscription());
                ResolvedSubscriptionDefinition subscription = subscriptionResolver.resolveRequired(subscriptionName);
                ListenerDefinition definition = ListenerDefinition.forAnnotatedMethod(beanName, method.getName(), payloadType)
                        .id(resolveAnnotatedId(annotation, beanName, method, subscription))
                        .subscription(subscriptionName)
                        .topic(subscription.topic())
                        .group(subscription.group())
                        .clientIdPrefix(subscription.clientIdPrefix())
                        .subscriptionType(subscription.subscriptionType())
                        .concurrency(resolveConcurrency(subscription))
                        .timeout(resolveTimeout(subscription))
                        .failurePolicy(resolveFailurePolicy(subscription))
                        .retryOptions(resolveRetryOptions(subscription))
                        .retryConfigured(resolveRetryConfigured(subscription))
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
            Class<?> resolvedPayloadType = resolveHandlerPayloadType(handlerType);
            validateHandlerPayloadType(definition, resolvedPayloadType);
            ListenerDefinition resolvedDefinition = resolveHandlerDefinition(definition, resolvedPayloadType);
            listeners.add(new RegisteredListener(resolvedDefinition,
                    new HandlerBeanListenerInvoker(applicationContext, resolvedDefinition.getBeanName())));
        }
        return listeners;
    }

    private ListenerDefinition resolveHandlerDefinition(ListenerDefinition definition, Class<?> payloadType) {
        ResolvedSubscriptionDefinition subscription = subscriptionResolver.resolveOptional(resolveText(definition.getSubscription()));
        String topic = definition.getTopic().isBlank() ? resolveTopic(subscription) : definition.getTopic();
        String group = definition.getGroup().isBlank() ? resolveGroup(subscription) : definition.getGroup();
        int concurrency = definition.getConcurrency() <= 0 ? resolveConcurrency(subscription) : definition.getConcurrency();
        Duration timeout = definition.getTimeout() == null ? resolveTimeout(subscription) : definition.getTimeout();
        return ListenerDefinition.forHandler(definition.getBeanName(), payloadType)
                .id(resolveHandlerId(definition, topic, group))
                .subscription(resolveText(definition.getSubscription()))
                .topic(topic)
                .group(group)
                .clientIdPrefix(resolveClientIdPrefix(definition, subscription))
                .subscriptionType(resolveSubscriptionType(definition, subscription))
                .concurrency(concurrency)
                .timeout(timeout)
                .failurePolicy(definition.getFailurePolicy() != null ? definition.getFailurePolicy() : resolveFailurePolicy(subscription))
                .retryOptions(definition.isRetryConfigured() ? definition.getRetryOptions() : resolveRetryOptions(subscription))
                .retryConfigured(definition.isRetryConfigured() || resolveRetryConfigured(subscription))
                .build();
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
        if (parameterTypes.length == 1) {
            if (!ReliableMessage.class.isAssignableFrom(parameterTypes[0])) {
                return parameterTypes[0];
            }
            Class<?> resolvedPayloadType = resolveMessagePayloadGeneric(method, 0);
            if (resolvedPayloadType != null && resolvedPayloadType != Object.class) {
                return resolvedPayloadType;
            }
            throw new ReliableMessageConfigurationException(
                    "单参数 ReliableMessage<T> 监听方法无法推断 payloadType，请显式设置 @ReliableMessageListener.payloadType: " + method);
        }
        if (parameterTypes.length == 2) {
            return parameterTypes[0];
        }
        throw new ReliableMessageConfigurationException("无法推断监听方法的 payloadType: " + method);
    }

    private Class<?> resolveMessagePayloadGeneric(Method method, int parameterIndex) {
        return ResolvableType.forMethodParameter(method, parameterIndex)
                .as(ReliableMessage.class)
                .getGeneric(0)
                .resolve();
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

    private Class<?> resolveHandlerPayloadType(Class<?> handlerType) {
        Class<?> resolvedPayloadType = ResolvableType.forClass(handlerType)
                .as(ReliableMessageHandler.class)
                .getGeneric(0)
                .resolve();
        if (resolvedPayloadType == null) {
            throw new ReliableMessageConfigurationException("接口模式监听器无法推断处理器泛型: " + handlerType.getName());
        }
        return resolvedPayloadType;
    }

    private void validateHandlerPayloadType(ListenerDefinition definition, Class<?> resolvedPayloadType) {
        if (!definition.getPayloadType().isAssignableFrom(resolvedPayloadType)
                && !resolvedPayloadType.isAssignableFrom(definition.getPayloadType())) {
            throw new ReliableMessageConfigurationException("接口模式监听器 payloadType 与处理器泛型不匹配: "
                    + definition.getId()
                    + "，定义 payloadType="
                    + definition.getPayloadType().getName()
                    + "，处理器泛型="
                    + resolvedPayloadType.getName());
        }
    }

    private String resolveAnnotatedId(ReliableMessageListener annotation,
                                      String beanName,
                                      Method method,
                                      ResolvedSubscriptionDefinition subscription) {
        String configuredId = annotation.id().trim();
        if (!configuredId.isBlank()) {
            return configuredId;
        }
        return beanName + "#" + method.getName() + "(" + subscription.topic() + "," + subscription.group() + ")";
    }

    private String resolveHandlerId(ListenerDefinition definition, String topic, String group) {
        if (definition.getId() != null && !definition.getId().isBlank()) {
            return definition.getId();
        }
        return definition.getBeanName() + "(" + topic + "," + group + ")";
    }

    private String resolveTopic(ResolvedSubscriptionDefinition subscription) {
        if (subscription == null || subscription.topic().isBlank()) {
            throw new ReliableMessageConfigurationException("监听器未声明 topic，且未绑定逻辑订阅");
        }
        return subscription.topic();
    }

    private String resolveGroup(ResolvedSubscriptionDefinition subscription) {
        if (subscription == null || subscription.group().isBlank()) {
            throw new ReliableMessageConfigurationException("监听器未声明 group，且未绑定 Kafka 订阅 group");
        }
        return subscription.group();
    }

    private int resolveConcurrency(ResolvedSubscriptionDefinition subscription) {
        if (subscription != null && subscription.concurrency() != null && subscription.concurrency() > 0) {
            return subscription.concurrency();
        }
        return properties.getConsumer().getDefaultConcurrency();
    }

    private Duration resolveTimeout(ResolvedSubscriptionDefinition subscription) {
        if (subscription != null && subscription.timeout() != null) {
            return subscription.timeout();
        }
        return properties.getConsumer().getDefaultTimeout();
    }

    private ConsumerFailurePolicy resolveFailurePolicy(ResolvedSubscriptionDefinition subscription) {
        if (subscription != null && subscription.failurePolicy() != null) {
            return subscription.failurePolicy();
        }
        return ConsumerFailurePolicy.BLOCK;
    }

    private org.dw.reliablemessage.api.listener.ConsumerRetryOptions resolveRetryOptions(ResolvedSubscriptionDefinition subscription) {
        if (subscription != null && subscription.retryOptions() != null) {
            return subscription.retryOptions();
        }
        return org.dw.reliablemessage.api.listener.ConsumerRetryOptions.defaults();
    }

    private boolean resolveRetryConfigured(ResolvedSubscriptionDefinition subscription) {
        return subscription != null && subscription.retryConfigured();
    }

    private String resolveClientIdPrefix(ListenerDefinition definition, ResolvedSubscriptionDefinition subscription) {
        if (definition.getClientIdPrefix() != null && !definition.getClientIdPrefix().isBlank()) {
            return definition.getClientIdPrefix();
        }
        return subscription == null ? "" : subscription.clientIdPrefix();
    }

    private String resolveSubscriptionType(ListenerDefinition definition, ResolvedSubscriptionDefinition subscription) {
        if (definition.getSubscriptionType() != null && !definition.getSubscriptionType().isBlank()) {
            return definition.getSubscriptionType();
        }
        return subscription == null ? "" : subscription.subscriptionType();
    }

    private String resolveText(String value) {
        if (value == null) {
            return "";
        }
        return applicationContext.getEnvironment().resolvePlaceholders(value).trim();
    }

    private String requireText(String value, String message) {
        String text = resolveText(value);
        if (text.isBlank()) {
            throw new ReliableMessageConfigurationException(message);
        }
        return text;
    }
}
