package quick.start.boot.core.aop.support;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class GenericExceptionCompensateEventHandler {
    
    @Autowired
    private ApplicationContext applicationContext;
    
    @Autowired
    private TaskExecutor taskExecutor; // 配置异步执行器
    
    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void handleGenericExceptionCompensate(GenericExceptionCompensateEvent event) {
        Runnable compensationTask = () -> executeCompensation(event);
        
        if (event.isAsync()) {
            taskExecutor.execute(compensationTask);
        } else {
            compensationTask.run();
        }
    }
    
    private void executeCompensation(GenericExceptionCompensateEvent event) {
        try {
            Object compensator = applicationContext.getBean(event.getCompensatorBean());
            Method compensateMethod = findCompensateMethod(compensator, event.getCompensateMethod());
            
            Object[] invokeArgs = buildInvokeArgs(compensateMethod, event);
            compensateMethod.invoke(compensator, invokeArgs);
            
        } catch (Exception e) {
            log.error("Failed to execute compensation logic. compensator: {}, method: {}", 
                     event.getCompensatorBean(), event.getCompensateMethod(), e);
        }
    }
    
    private Method findCompensateMethod(Object compensator, String methodName) {
        return Arrays.stream(compensator.getClass().getMethods())
                .filter(method -> method.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Compensation method not found: " + methodName));
    }
    
    private Object[] buildInvokeArgs(Method method, GenericExceptionCompensateEvent event) {
        Class<?>[] parameterTypes = method.getParameterTypes();
        Object[] args = new Object[parameterTypes.length];
        
        for (int i = 0; i < parameterTypes.length; i++) {
            args[i] = resolveArgument(parameterTypes[i], event);
        }
        
        return args;
    }
    
    private Object resolveArgument(Class<?> parameterType, GenericExceptionCompensateEvent event) {
        if (Exception.class.isAssignableFrom(parameterType)) {
            return event.getException();
        }
        if (Map.class.isAssignableFrom(parameterType)) {
            return event.getExtraParams();
        }
        if (Object[].class.isAssignableFrom(parameterType)) {
            return event.getMethodArgs();
        }
        if (String.class.equals(parameterType) && event.getExtraParams().containsKey("methodName")) {
            return event.getExtraParams().get("methodName");
        }
        // 可以继续添加其他类型的参数解析
        
        return null;
    }
}