package org.dw.ai.web.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Web starter 配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.web")
public class QuickAiWebProperties {

    /**
     * 是否启用 Web 接口模板。
     */
    private boolean enabled = true;

    /**
     * 接口基础路径。
     */
    private String basePath = "/quick-ai/api";

    /**
     * SSE 输出配置。
     */
    private final Sse sse = new Sse();

    @Getter
    @Setter
    public static class Sse {

        /**
         * SSE emitter 超时时间，0 表示不超时。
         */
        private long timeoutMillis = 0L;

    }

}
