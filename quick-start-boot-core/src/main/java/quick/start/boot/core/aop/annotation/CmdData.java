package quick.start.boot.core.aop.annotation;

/**
 * <p>CmdData .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/12/21    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/12/21 09:08
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 指令数据
 */

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface CmdData {

    /**
     * 最小长度
     */
    int minLen() default 0;

    /**
     * 解析对象类型；void.class 表示未指定
     */
    Class<?> dataType() default void.class;

    /**
     * 位长度
     */
    int bitLen() default 1;

    /**
     * 位开始位置
     */
    int bitStart() default 0;

    /**
     * 取哪个属性的位运算
     */
    String bitName() default "";

}
