package org.dw.netty.common.condition;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Conditional;

@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(OnNettyProtocolCondition.class)
public @interface ConditionalOnNettyProtocol {

    /**
     * 允许命中的协议名集合，只要当前 `netty.protocol.name` 命中其中之一就装配。
     */
    String[] value();

}
