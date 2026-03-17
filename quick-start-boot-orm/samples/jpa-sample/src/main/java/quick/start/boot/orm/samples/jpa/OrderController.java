package quick.start.boot.orm.samples.jpa;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 示例订单控制器。
 */
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/bootstrap")
    public OrderEntity bootstrap() {
        return orderService.bootstrap();
    }

    @GetMapping
    public List<OrderEntity> list() {
        return orderService.findAll();
    }

}
