package quick.start.boot.orm.beansearcher;

import javax.sql.DataSource;

import cn.zhxu.bs.BeanSearcher;
import cn.zhxu.bs.bean.DbField;
import cn.zhxu.bs.bean.SearchBean;
import cn.zhxu.bs.boot.BeanSearcherAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bean Searcher starter 上下文测试。
 */
class BeanSearcherStarterContextTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(BeanSearcherAutoConfiguration.class))
            .withBean(DataSource.class,
                    () -> new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).build());

    @Test
    void shouldRegisterNativeBeanSearcherBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(BeanSearcher.class);
            assertThat(OrderReportRow.class).isNotNull();
        });
    }

    @Test
    void shouldAllowQueryPropertiesConfiguration() {
        contextRunner.withPropertyValues(
                        "bean-searcher.params.pagination.max-allowed-size=200",
                        "bean-searcher.params.pagination.default-size=20")
                .run(context -> assertThat(context).hasSingleBean(BeanSearcher.class));
    }

    /**
     * 这个读模型用于验证复杂查询注解在 starter 场景下可以直接声明。
     */
    @SearchBean(
            tables = """
                    t_order o
                    left join t_order_item oi on oi.order_id = o.id
                    """,
            where = "o.deleted = 0",
            groupBy = "o.id",
            having = "sum(oi.total_amount) > 0",
            orderBy = "o.id desc"
    )
    static class OrderReportRow {

        @DbField("o.id")
        private Long id;

        @DbField("sum(oi.total_amount)")
        private java.math.BigDecimal totalAmount;

        public Long getId() {
            return id;
        }

        public java.math.BigDecimal getTotalAmount() {
            return totalAmount;
        }

    }

}
