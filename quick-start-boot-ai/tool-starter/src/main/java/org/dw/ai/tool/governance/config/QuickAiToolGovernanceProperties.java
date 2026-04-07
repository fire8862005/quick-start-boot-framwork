package org.dw.ai.tool.governance.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 工具治理配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.tool")
public class QuickAiToolGovernanceProperties {

    /**
     * 默认超时时间，单位毫秒。
     */
    private long defaultTimeoutMillis = 10_000L;

    /**
     * 严格审批模式；开启后命中审批策略且未放行的工具直接阻断执行。
     */
    private boolean strictApproval = false;

    private final Idempotency idempotency = new Idempotency();

    @Getter
    @Setter
    public static class Idempotency {

        /**
         * 是否启用内存幂等缓存。
         */
        private boolean enabled = true;

        /**
         * 内存幂等缓存最大保留条数。
         * <p>
         * 超过上限后会按最近最少使用顺序淘汰，避免长时间运行时缓存无限增长。
         */
        private int maxEntries = 1_024;

    }

}
