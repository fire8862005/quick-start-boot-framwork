package quick.start.boot.masking.jackson.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.core.builtin.AlwaysMaskingPolicy;

/**
 * 声明字符串属性的数据掩码策略与决策器。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT })
public @interface Mask {

    Class<? extends MaskingStrategy> strategy();

    Class<? extends MaskingPolicy> policy() default AlwaysMaskingPolicy.class;

}
