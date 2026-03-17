package quick.start.boot.orm.samples.beansearcher;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bean Searcher 示例应用测试。
 */
@SpringBootTest
class BeanSearcherSampleApplicationTests {

    @Autowired
    private OrderReportService orderReportService;

    @Test
    void shouldQueryReportRows() {
        var result = orderReportService.page("", 1, 20);

        assertThat(result.getDataList()).isNotEmpty();
        assertThat(result.getDataList().get(0).getTotalAmount()).isNotNull();
    }

}
