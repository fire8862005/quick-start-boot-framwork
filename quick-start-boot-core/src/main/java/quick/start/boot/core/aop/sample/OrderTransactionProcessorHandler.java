package quick.start.boot.core.aop.sample;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.UnifiedTransactionEvent;

/**
 * 统一事务处理器示例（推荐注解用法）
 */
@Slf4j
@Component("orderTransactionProcessorHandler")
public class OrderTransactionProcessorHandler {

    public void handleOrderSuccess(UnifiedTransactionEvent event) {
        log.info("Order success handled. txId: {}, businessType: {}, extra: {}",
                event.getTransactionId(), event.getBusinessType(), event.getExtraParams());
    }

    public void handleOrderFailure(UnifiedTransactionEvent event) {
        log.warn("Order failure handled. txId: {}, businessType: {}, error: {}, extra: {}",
                event.getTransactionId(),
                event.getBusinessType(),
                event.getException() == null ? null : event.getException().getMessage(),
                event.getExtraParams());
    }
}
