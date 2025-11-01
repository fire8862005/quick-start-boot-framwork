package quick.start.boot.core.aop.support;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.context.ApplicationEvent;

import lombok.Getter;
import quick.start.boot.core.aop.enums.TransactionStatus;

/**
 * 统一事务事件
 */
@Getter
public class UnifiedTransactionEvent extends ApplicationEvent {
    
    private final TransactionStatus status;
    private final String handlerBean;
    private final String handlerMethod;
    private final Object[] methodArgs;
    private final Object result;
    private final Exception exception;
    private final Map<String, Object> extraParams;
    private final boolean async;
    private final String businessType;
    private final String transactionId;
    private final Long timestamp;
    
    public UnifiedTransactionEvent(Object source, TransactionStatus status, String handlerBean,
                                   String handlerMethod, Object[] methodArgs, Object result,
                                   Exception exception, Map<String, Object> extraParams,
                                   boolean async, String businessType) {
        super(source);
        this.status = status;
        this.handlerBean = handlerBean;
        this.handlerMethod = handlerMethod;
        this.methodArgs = methodArgs;
        this.result = result;
        this.exception = exception;
        this.extraParams = extraParams;
        this.async = async;
        this.businessType = businessType;
        this.timestamp = System.currentTimeMillis();
        this.transactionId = "tx_" + System.currentTimeMillis() + "_" + ThreadLocalRandom.current().nextInt(1000);
    }

}