package quick.start.boot.orm.samples.jpa;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 示例订单服务。
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional
    public OrderEntity bootstrap() {
        OrderEntity entity = new OrderEntity();
        entity.setCustomerId(2001L);
        entity.setOrderNo("JPA-SAMPLE-001");
        return orderRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<OrderEntity> findAll() {
        return orderRepository.findAll();
    }

}
