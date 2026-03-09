package quick.start.boot.core.support;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.aop.annotation.ExceptionCompensate;
import quick.start.boot.core.aop.annotation.TransactionalProcessor;
import quick.start.boot.core.constant.UnifiedTransactionConstants;
import quick.start.boot.core.enums.TransactionStatus;

@Slf4j
@Component
public class UnifiedTransactionEventHandler implements SmartInitializingSingleton {
    
    @Resource
    private ApplicationContext applicationContext;
    
    @Autowired(required = false)
    private TaskExecutor taskExecutor;
    
    private final Map<String, Method> methodCache = new ConcurrentHashMap<>();
    
    @Override
    public void afterSingletonsInstantiated() {
        log.info("Starting validation for @TransactionalProcessor/@ExceptionCompensate configurations...");
        String[] beanNames = applicationContext.getBeanDefinitionNames();
        for (String beanName : beanNames) {
            Object bean = applicationContext.getBean(beanName);
            // 扫描所有方法
            ReflectionUtils.doWithMethods(bean.getClass(), method -> {
                TransactionalProcessor processor = method.getAnnotation(TransactionalProcessor.class);
                ExceptionCompensate compensate = method.getAnnotation(ExceptionCompensate.class);
                if (processor != null && compensate != null) {
                    log.warn("Both @TransactionalProcessor and @ExceptionCompensate found on {}.{}. " +
                                    "This can trigger duplicate failure handlers.",
                            bean.getClass().getSimpleName(), method.getName());
                }
                if (processor != null) {
                    validateProcessor(processor, method.getName(), bean.getClass().getSimpleName());
                }
                if (compensate != null) {
                    validateExceptionCompensate(compensate, method.getName(), bean.getClass().getSimpleName());
                }
            });
        }
        log.info("@TransactionalProcessor/@ExceptionCompensate configurations validation completed.");
    }

    private void validateProcessor(TransactionalProcessor processor, String methodName, String className) {
        // 校验成功处理器
        validateHandler(processor.successHandler(), processor.successHandlerClass(), 
                        processor.successMethod(), UnifiedTransactionConstants.HANDLER_TYPE_SUCCESS,
                        methodName, className, "@TransactionalProcessor");
        
        // 校验失败处理器
        validateHandler(processor.failureHandler(), processor.failureHandlerClass(), 
                        processor.failureMethod(), UnifiedTransactionConstants.HANDLER_TYPE_FAILURE,
                        methodName, className, "@TransactionalProcessor");
    }

    private void validateExceptionCompensate(ExceptionCompensate compensate, String methodName, String className) {
        if (!StringUtils.hasText(compensate.compensator())) {
            log.warn("No compensator configured for @ExceptionCompensate on {}.{}",
                    className, methodName);
            return;
        }

        validateHandler(compensate.compensator(), void.class,
                compensate.compensateMethod(), UnifiedTransactionConstants.HANDLER_TYPE_FAILURE,
                methodName, className, "@ExceptionCompensate");
    }

    private void validateHandler(String beanName, Class<?> beanClass, String methodName, 
                                 String type, String sourceMethod, String sourceClass, String annotationName) {
        String targetBean = beanName;
        if (beanClass != null && beanClass != void.class) {
            String[] names = applicationContext.getBeanNamesForType(beanClass);
            if (names.length == 0) {
                throw new IllegalStateException(String.format(
                    "Invalid %s on %s.%s: No bean found for %s handler class %s",
                    annotationName, sourceClass, sourceMethod, type, beanClass.getName()));
            }
            targetBean = names[0];
        }

        if (StringUtils.hasText(targetBean)) {
            if (!applicationContext.containsBean(targetBean)) {
                throw new IllegalStateException(String.format(
                    "Invalid %s on %s.%s: %s handler bean '%s' not found",
                    annotationName, sourceClass, sourceMethod, type, targetBean));
            }
            
            Object handler = applicationContext.getBean(targetBean);
            try {
                findHandlerMethod(handler, methodName);
            } catch (Exception e) {
                throw new IllegalStateException(String.format(
                    "Invalid %s on %s.%s: %s handler method '%s' not found in bean '%s'",
                    annotationName, sourceClass, sourceMethod, type, methodName, targetBean));
            }
        }
    }

    /**
     * 处理事务成功事件（事务提交后执行）
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSuccessEvent(UnifiedTransactionEvent event) {
        if (event.getStatus() != TransactionStatus.SUCCESS) {
            return;
        }
        
        executeHandler(event, UnifiedTransactionConstants.HANDLER_TYPE_SUCCESS);
    }
    
    /**
     * 处理事务失败事件（事务回滚后执行）
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void handleFailureEvent(UnifiedTransactionEvent event) {
        if (event.getStatus() != TransactionStatus.FAILURE) {
            return;
        }
        
        executeHandler(event, UnifiedTransactionConstants.HANDLER_TYPE_FAILURE);
    }
    
    private void executeHandler(UnifiedTransactionEvent event, String handlerType) {
        String handlerBean = event.getHandlerBean();
        String handlerMethod = event.getHandlerMethod();
        
        if (!StringUtils.hasText(handlerBean)) {
            log.debug("No {} handler configured for transaction: {}", handlerType, event.getTransactionId());
            return;
        }
        
        try {
            Object handler = applicationContext.getBean(handlerBean);
            Method method = findHandlerMethod(handler, handlerMethod);
            
            Runnable task = () -> invokeHandlerMethod(handler, method, event);
            
            if (event.isAsync()) {
                // 异步执行，优先使用注入的线程池
                if (taskExecutor != null) {
                    taskExecutor.execute(task);
                } else {
                    CompletableFuture.runAsync(task)
                        .exceptionally(throwable -> {
                            log.error("Async {} handler execution failed for transaction: {}", 
                                     handlerType, event.getTransactionId(), throwable);
                            return null;
                        });
                }
            } else {
                // 同步执行
                task.run();
            }
            
            log.info("{} handler executed successfully for transaction: {}", 
                    handlerType, event.getTransactionId());
            
        } catch (Exception e) {
            log.error("Failed to execute {} handler for transaction: {}", 
                     handlerType, event.getTransactionId(), e);
        }
    }
    
    private Method findHandlerMethod(Object handler, String methodName) {
        String cacheKey = handler.getClass().getName() + "#" + methodName;
        return methodCache.computeIfAbsent(cacheKey, key -> 
            Arrays.stream(handler.getClass().getMethods())
                .filter(method -> method.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Handler method not found: " + methodName + " in bean: " + handler.getClass().getSimpleName()))
        );
    }
    
    private void invokeHandlerMethod(Object handler, Method method, UnifiedTransactionEvent event) {
        try {
            Object[] args = buildInvokeArgs(method, event);
            method.invoke(handler, args);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke handler method: " + method.getName(), e);
        }
    }
    
    private Object[] buildInvokeArgs(Method method, UnifiedTransactionEvent event) {
        Class<?>[] parameterTypes = method.getParameterTypes();
        Object[] args = new Object[parameterTypes.length];
        
        for (int i = 0; i < parameterTypes.length; i++) {
            args[i] = resolveArgument(parameterTypes[i], event);
        }
        
        return args;
    }
    
    private Object resolveArgument(Class<?> parameterType, UnifiedTransactionEvent event) {
        if (UnifiedTransactionEvent.class.isAssignableFrom(parameterType)) {
            return event;
        }
        if (Object[].class.isAssignableFrom(parameterType)) {
            return event.getMethodArgs();
        }
        if (Map.class.isAssignableFrom(parameterType)) {
            return event.getExtraParams();
        }
        if (Exception.class.isAssignableFrom(parameterType) && event.getException() != null) {
            return event.getException();
        }
        if (parameterType.isInstance(event.getResult())) {
            return event.getResult();
        }
        if (String.class.equals(parameterType)) {
            if (UnifiedTransactionConstants.EXCEPTION_COMPENSATE_COMPAT_MODE.equals(event.getBusinessType())
                    && event.getExtraParams() != null
                    && event.getExtraParams().containsKey(UnifiedTransactionConstants.EXTRA_PARAM_METHOD_NAME)) {
                return event.getExtraParams().get(UnifiedTransactionConstants.EXTRA_PARAM_METHOD_NAME);
            }
            return event.getTransactionId();
        }
        
        return null;
    }
}
