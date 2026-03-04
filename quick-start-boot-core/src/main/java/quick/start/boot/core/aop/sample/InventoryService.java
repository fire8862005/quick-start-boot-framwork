package quick.start.boot.core.aop.sample;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import quick.start.boot.core.aop.annotation.ExceptionCompensate;

@Service
public class InventoryService {

    /**
     * 供 OrderService 调用的库存逻辑（非注解入口，避免重复补偿触发）。
     */
    public void updateInventory(String productId, int quantity) {
        doUpdateInventory(productId, quantity);
    }

    /**
     * 兼容注解独立示例：
     * 直接调用该方法时，会触发 @ExceptionCompensate -> UnifiedTransactionEvent(FAILURE) 链路。
     */
    @Transactional(rollbackFor = Exception.class)
    @ExceptionCompensate(
        value = SampleException.class,
        compensator = "inventoryCompensator",
        compensateMethod = "handleInventoryShortage"
    )
    public void updateInventoryWithCompensation(String productId, int quantity) {
        doUpdateInventory(productId, quantity);
    }

    private void doUpdateInventory(String productId, int quantity) {
        if (quantity > getAvailableStock(productId)) {
            throw new SampleException();
        }
    }

    private int getAvailableStock(String productId) {
        return 0;
    }
}
