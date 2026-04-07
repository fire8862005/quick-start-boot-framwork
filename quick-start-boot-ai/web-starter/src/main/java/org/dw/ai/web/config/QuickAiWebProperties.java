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

    /**
     * Evaluation 调试接口配置。
     */
    private final Evaluation evaluation = new Evaluation();

    @Getter
    @Setter
    public static class Sse {

        /**
         * SSE emitter 超时时间，0 表示不超时。
         */
        private long timeoutMillis = 0L;

    }

    @Getter
    @Setter
    public static class Evaluation {

        /**
         * 是否启用 evaluation 调试接口。
         * <p>
         * 默认关闭，避免 prompt trace 和运行评测数据在未注意时被直接暴露成 HTTP 接口。
         */
        private boolean enabled = false;

        /**
         * evaluation 调试接口的内建鉴权模式。
         */
        private QuickAiWebAuthMode authMode = QuickAiWebAuthMode.TOKEN;

        /**
         * TOKEN 模式下使用的固定请求头名称。
         */
        private String authHeaderName = "X-Quick-AI-Evaluation-Token";

        /**
         * TOKEN 模式下使用的固定 token。
         * <p>
         * 当 evaluation.enabled=true 且 authMode=TOKEN 时必须显式配置，避免调试接口无保护启动。
         */
        private String authToken;

    }

}
