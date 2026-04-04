package org.dw.ai.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个可供模型调用的工具方法。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AgentTool {

    /**
     * 工具名称；为空时使用方法名。
     */
    String name() default "";

    /**
     * 工具说明，直接影响模型对工具的理解。
     */
    String description();

    /**
     * 是否允许工具直接把结果返回给用户。
     */
    boolean returnDirect() default false;

    /**
     * 工具分组。
     */
    String group() default "default";

    /**
     * 风险级别。
     */
    org.dw.ai.api.model.AgentToolRiskLevel riskLevel() default org.dw.ai.api.model.AgentToolRiskLevel.LOW;

    /**
     * 单次调用的超时时间，单位毫秒；小于等于 0 表示走默认策略。
     */
    long timeoutMillis() default 0;

    /**
     * 是否启用幂等缓存。
     */
    boolean idempotent() default false;

    /**
     * 审批策略。
     */
    org.dw.ai.api.model.AgentToolApprovalMode approvalMode() default org.dw.ai.api.model.AgentToolApprovalMode.NONE;

}
