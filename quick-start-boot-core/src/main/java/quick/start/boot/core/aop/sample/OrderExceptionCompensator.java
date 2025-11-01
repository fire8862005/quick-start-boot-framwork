package quick.start.boot.core.aop.sample;

/**
 * <p>OrderExceptionCompensator .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/11/1    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/11/1 13:34
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.aop.support.ExceptionCompensator;

/**
 * 订单异常补偿处理器
 */
@Component("orderExceptionCompensator")
@Slf4j
public class OrderExceptionCompensator implements ExceptionCompensator {

    // @Autowired
    // private NotificationService notificationService;
    //
    // @Autowired
    // private OrderStatusService orderStatusService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleOrderException(Object[] originalArgs, Exception exception,
                                     Map<String, Object> extraParams) {
        String orderId = (String) originalArgs[0];

        // 更新订单状态为异常
        markOrderAsFailed(orderId, exception.getMessage());

        // 发送通知
        sendOrderExceptionAlert(orderId, exception);

        log.warn("Order process failed, executed compensation. orderId: {}", orderId);
    }

    private void sendOrderExceptionAlert(String orderId, Exception exception) {

    }

    private void markOrderAsFailed(String orderId, String message) {

    }
}
