package quick.start.boot.orm.samples.beansearcher;

import java.math.BigDecimal;

import cn.zhxu.bs.bean.DbField;
import cn.zhxu.bs.bean.SearchBean;

/**
 * 示例订单报表行。
 */
@SearchBean(
        tables = """
                t_order o
                left join t_order_item oi on oi.order_id = o.id
                left join t_customer c on c.id = o.customer_id
                """,
        where = "o.deleted = 0",
        groupBy = "o.id, o.order_no, c.customer_name",
        having = "sum(oi.total_amount) > 0",
        orderBy = "o.id desc"
)
public class OrderReportRow {

    @DbField("o.id")
    private Long id;

    @DbField("o.order_no")
    private String orderNo;

    @DbField("c.customer_name")
    private String customerName;

    @DbField("sum(oi.total_amount)")
    private BigDecimal totalAmount;

    public Long getId() {
        return id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public String getCustomerName() {
        return customerName;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

}
