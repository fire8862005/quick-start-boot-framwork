package quick.start.boot.orm.samples.mybatisplus;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MyBatis Plus 示例应用测试。
 */
@SpringBootTest
class MybatisPlusSampleApplicationTests {

    @Autowired
    private SyncTaskService syncTaskService;

    @Test
    void shouldFillAuditFields() {
        SyncTaskPo task = syncTaskService.bootstrap();

        assertThat(task.getCreateBy()).isEqualTo(2002L);
        assertThat(task.getUpdateBy()).isEqualTo(2002L);
        assertThat(task.getCreateTime()).isNotNull();
        assertThat(task.getUpdateTime()).isNotNull();
    }

}
