package quick.start.boot.orm.samples.beansearcher;

import cn.zhxu.bs.SearchResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 示例订单报表控制器。
 */
@RestController
@RequestMapping("/reports/orders")
public class OrderReportController {

    private final OrderReportService orderReportService;

    public OrderReportController(OrderReportService orderReportService) {
        this.orderReportService = orderReportService;
    }

    @GetMapping
    public SearchResult<OrderReportRow> page(
            @RequestParam(defaultValue = "") String customerName,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orderReportService.page(customerName, page, size);
    }

}
