package quick.start.boot.core.aop.sample;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import quick.start.boot.core.aop.annotation.ExceptionCompensate;
import quick.start.boot.core.aop.annotation.TransactionalProcessor;

@Service
public class OrderService {

    private final InventoryService inventoryService;

    public OrderService(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    /**
     * 兼容写法示例：@ExceptionCompensate
     * 内部会映射到统一事务失败处理链路。
     */
    @Transactional(rollbackFor = Exception.class)
    @ExceptionCompensate(
        value = SampleException.class,
        compensator = "orderExceptionCompensator",
        compensateMethod = "handleOrderException",
        async = true,
        argsExtract = "{'orderId': #args[0], 'amount': #args[1]}"
    )
    public void processOrder(String orderId, int amount) {
        // 主业务逻辑
        // validateOrder(orderId);
        // processPayment(orderId, amount);
        inventoryService.updateInventory(orderId, amount);
        
        // 如果抛出 SampleException，会自动触发失败处理
    }

    /**
     * 推荐写法示例：@TransactionalProcessor
     * 统一配置成功/失败后处理。
     */
    @Transactional(rollbackFor = Exception.class)
    @TransactionalProcessor(
        successHandler = "orderTransactionProcessorHandler",
        successMethod = "handleOrderSuccess",
        failureHandler = "orderTransactionProcessorHandler",
        failureMethod = "handleOrderFailure",
        rollbackFor = SampleException.class,
        argsExtract = "{'orderId': #orderId, 'amount': #amount}",
        async = true,
        businessType = "ORDER"
    )
    public void processOrderWithTransactionalProcessor(String orderId, int amount) {
        if (amount <= 0) {
            throw new SampleException();
        }
        inventoryService.updateInventory(orderId, amount);
    }
}
