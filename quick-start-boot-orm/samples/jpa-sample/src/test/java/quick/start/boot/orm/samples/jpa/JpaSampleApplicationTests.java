package quick.start.boot.orm.samples.jpa;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JPA 示例应用测试。
 */
@SpringBootTest
class JpaSampleApplicationTests {

    @Autowired
    private OrderService orderService;

    @Test
    void shouldFillAuditFields() {
        OrderEntity entity = orderService.bootstrap();

        assertThat(entity.getCreateBy()).isEqualTo(1001L);
        assertThat(entity.getUpdateBy()).isEqualTo(1001L);
        assertThat(entity.getCreateTime()).isNotNull();
        assertThat(entity.getUpdateTime()).isNotNull();
    }

}
