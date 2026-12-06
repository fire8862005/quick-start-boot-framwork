package org.dw.cache.autoconfigure;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * QuickCache 模块统一启用开关。
 * <p>
 * 所有自动配置切片统一标注该条件，确保 {@code quick.cache.enabled=false} 时一致退让。
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "quick.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface ConditionalOnQuickCacheEnabled {

}
