package org.dw.netty.sample;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Netty Starter 示例应用启动类
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettySampleApplication
 */
@SpringBootApplication
@EnableScheduling
public class NettySampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(NettySampleApplication.class, args);
    }
} 