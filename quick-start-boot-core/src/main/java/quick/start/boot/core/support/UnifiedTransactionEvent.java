package quick.start.boot.core.support;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.context.ApplicationEvent;

import lombok.Getter;
import quick.start.boot.core.constant.UnifiedTransactionConstants;
import quick.start.boot.core.enums.TransactionStatus;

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
        this.transactionId = UnifiedTransactionConstants.TRANSACTION_ID_PREFIX
                + System.currentTimeMillis()
                + "_"
                + ThreadLocalRandom.current().nextInt(1000);
    }

}
