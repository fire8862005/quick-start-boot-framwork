package org.dw.netty.sample.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 示例 Web MVC 配置。
 * <p>
 * 当前仅服务于 Sample 工程的 HTTP 演示接口，
 * 用于放开跨域访问，避免被误解为框架默认 Web 配置。
 */
@Configuration
public class SampleWebMvcConfig {

    /**
     * Sample HTTP 接口的跨域配置。
     */
    @Bean
    public WebMvcConfigurer sampleWebMvcConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/**")
                        .allowedOriginPatterns("*")
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                        .allowedHeaders("*")
                        .allowCredentials(true);
            }
        };
    }
}
