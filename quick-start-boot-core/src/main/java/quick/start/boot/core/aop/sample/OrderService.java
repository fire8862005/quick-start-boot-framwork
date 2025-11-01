package quick.start.boot.core.aop.sample;

import org.springframework.stereotype.Service;

import quick.start.boot.core.aop.annotation.ExceptionCompensate;

@Service
public class OrderService {
    
    @ExceptionCompensate(
        value = {SampleException.class, SampleException.class},
        compensator = "orderExceptionCompensator",
        compensateMethod = "handleOrderException",
        async = true,
        argsExtract = "{'orderId': #args[0], 'amount': #args[1]}"
    )
    public void processOrder(String orderId, int amount) {
        // 主业务逻辑
        // validateOrder(orderId);
        // processPayment(orderId, amount);
        updateInventory(orderId,amount);
        
        // 如果抛出 OrderException 或 PaymentException，会自动触发补偿
    }
    
    @ExceptionCompensate(
        value = SampleException.class,
        compensator = "inventoryCompensator", 
        compensateMethod = "handleInventoryShortage"
    )
    public void updateInventory(String productId, int quantity) {
        // 库存更新逻辑
        if (quantity > getAvailableStock(productId)) {
            throw new SampleException();
        }
        // ...
    }

    private int getAvailableStock(String productId) {
        return 0;
    }
}