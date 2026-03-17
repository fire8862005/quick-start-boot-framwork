package quick.start.boot.orm.samples.beansearcher;

import java.util.LinkedHashMap;
import java.util.Map;

import cn.zhxu.bs.BeanSearcher;
import cn.zhxu.bs.SearchResult;
import org.springframework.stereotype.Service;

/**
 * 示例订单报表服务。
 */
@Service
public class OrderReportService {

    private final BeanSearcher beanSearcher;

    public OrderReportService(BeanSearcher beanSearcher) {
        this.beanSearcher = beanSearcher;
    }

    public SearchResult<OrderReportRow> page(String customerName, int page, int size) {
        Map<String, Object> params = new LinkedHashMap<>();
        if (customerName != null && !customerName.isBlank()) {
            params.put("customerName-like", customerName);
        }
        params.put("page", page);
        params.put("size", size);
        params.put("sort", "totalAmount");
        params.put("order", "desc");
        return beanSearcher.search(OrderReportRow.class, params);
    }

}
