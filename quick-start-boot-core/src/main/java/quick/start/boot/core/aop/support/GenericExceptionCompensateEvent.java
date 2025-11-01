package quick.start.boot.core.aop.support;

import java.util.Map;

import org.springframework.context.ApplicationEvent;

import lombok.Getter;

/**
 * 通用异常补偿事件
 */
@Getter
public class GenericExceptionCompensateEvent extends ApplicationEvent {
    
    private final String compensatorBean;
    private final String compensateMethod;
    private final Object[] methodArgs;
    private final Exception exception;
    private final Map<String, Object> extraParams;
    private final boolean async;
    private final Long timestamp;
    
    public GenericExceptionCompensateEvent(Object source, String compensatorBean, 
                                         String compensateMethod, Object[] methodArgs,
                                         Exception exception, Map<String, Object> extraParams,
                                         boolean async) {
        super(source);
        this.compensatorBean = compensatorBean;
        this.compensateMethod = compensateMethod;
        this.methodArgs = methodArgs;
        this.exception = exception;
        this.extraParams = extraParams;
        this.async = async;
        this.timestamp = System.currentTimeMillis();
    }
}