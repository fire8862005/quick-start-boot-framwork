package org.dw.netty.sample;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 示例应用启动入口。
 * <p>
 * 仅扫描 sample 自身组件，框架基础设施统一由 starter 自动配置提供。
 */
@SpringBootApplication
public class NettySampleApplication {

    public static void main(String[] args) {
        // Sample 入口不做任何额外手工装配，刻意让所有行为都通过 starter 自动配置完成。
        SpringApplication.run(NettySampleApplication.class, args);
    }

}
