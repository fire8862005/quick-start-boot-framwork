package quick.start.boot.core.aop.sample;

import java.util.Map;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ExceptionCompensator;

/**
 * 库存异常补偿处理器（兼容注解示例）
 */
@Slf4j
@Component("inventoryCompensator")
public class InventoryCompensator implements ExceptionCompensator {

    public void handleInventoryShortage(Object[] originalArgs, Exception exception,
                                        Map<String, Object> extraParams) {
        String productId = (String) originalArgs[0];
        Integer quantity = (Integer) originalArgs[1];
        log.warn("Inventory shortage compensated. productId: {}, quantity: {}, msg: {}, extra: {}",
                productId, quantity, exception.getMessage(), extraParams);
    }
}
