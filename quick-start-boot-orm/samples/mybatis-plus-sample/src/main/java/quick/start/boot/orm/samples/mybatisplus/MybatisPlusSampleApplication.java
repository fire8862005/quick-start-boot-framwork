package quick.start.boot.orm.samples.mybatisplus;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * MyBatis Plus 治理示例应用。
 */
@SpringBootApplication
@MapperScan("quick.start.boot.orm.samples.mybatisplus")
public class MybatisPlusSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(MybatisPlusSampleApplication.class, args);
    }

}
