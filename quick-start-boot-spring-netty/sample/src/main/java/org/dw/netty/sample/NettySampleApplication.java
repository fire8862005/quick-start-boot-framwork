package org.dw.netty.sample;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Netty Starter 示例应用启动类
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettySampleApplication
 */
@SpringBootApplication
@ComponentScan("org.dw.netty") // 确保覆盖实现类所在的包
public class NettySampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(NettySampleApplication.class, args);
    }
} 