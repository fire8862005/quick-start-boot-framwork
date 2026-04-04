package org.dw.ai.evaluation.autoconfigure;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 轻量评测配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.evaluation")
public class QuickAiEvaluationProperties {

    /**
     * 内存 prompt trace 的最大保留条数，超过后按最早写入淘汰。
     */
    private int maxPromptTraces = 1000;

}
