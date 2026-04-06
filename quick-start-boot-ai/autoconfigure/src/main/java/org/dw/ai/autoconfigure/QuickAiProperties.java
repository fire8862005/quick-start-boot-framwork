package org.dw.ai.autoconfigure;

import lombok.Getter;
import lombok.Setter;
import org.dw.ai.autoconfigure.approval.ApprovalWebAuthMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 骨架基础配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai")
public class QuickAiProperties {

    private final Execution execution = new Execution();

    private final Approval approval = new Approval();

    @Getter
    @Setter
    public static class Execution {

        /**
         * 单次 tool loop 的最大迭代次数。
         */
        private int maxToolIterations = 4;

        /**
         * 单次记忆读取的默认 topK。
         */
        private int memoryTopK = 5;

    }

    @Getter
    @Setter
    public static class Approval {

        /**
         * 审批回调公开基础地址；为空时控制台通知只打印 runId。
         */
        private String publicBaseUrl;

        /**
         * Web 审批入口配置。
         */
        private final Web web = new Web();

        /**
         * 审批通知配置。
         */
        private final Notification notification = new Notification();

        @Getter
        @Setter
        public static class Web {

            /**
             * 是否启用内置审批 Web 入口。
             */
            private boolean enabled = true;

            /**
             * 审批入口基础路径。
             */
            private String basePath = "/quick-ai/approvals";

            /**
             * 审批入口的内建鉴权模式。
             * <p>
             * 默认走轻量 token 鉴权，避免审批接口在没有外层网关保护时直接裸露到公网。
             * 如果确定由外层统一鉴权，或只在本地调试，可以显式改成 NONE。
             */
            private ApprovalWebAuthMode authMode = ApprovalWebAuthMode.TOKEN;

            /**
             * TOKEN 模式下使用的固定请求头名称。
             */
            private String authHeaderName = "X-Quick-AI-Approval-Token";

            /**
             * TOKEN 模式下使用的固定 token。
             * <p>
             * 默认模式要求显式配置这个值，否则启动时直接失败，避免高风险接口以无鉴权方式启动。
             */
            private String authToken;

        }

        @Getter
        @Setter
        public static class Notification {

            /**
             * 是否启用控制台审批通知。
             */
            private boolean consoleEnabled = true;

            /**
             * 可选 webhook 地址，用于把审批请求推送到外部系统。
             */
            private String webhookUrl;

            /**
             * 审批通知 HTTP 连接超时，单位毫秒。
             */
            private int connectTimeoutMillis = 3_000;

            /**
             * 审批通知 HTTP 读取超时，单位毫秒。
             */
            private int readTimeoutMillis = 10_000;

        }

    }

}
