package org.dw.netty.common.condition;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;

import org.dw.netty.api.constant.ProtocolNames;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 基于 `netty.protocol.name` 的条件装配判断器。
 * <p>
 * 让同一套 starter 可以在单协议模式下按需启用对应协议链路的 Bean。
 */
public class OnNettyProtocolCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Map<String, Object> attributes = metadata.getAnnotationAttributes(ConditionalOnNettyProtocol.class.getName());
        if (attributes == null) {
            return false;
        }
        Object rawProtocols = attributes.get("value");
        if (!(rawProtocols instanceof String[] protocols) || protocols.length == 0) {
            return false;
        }
        // 当前框架采用静态单协议模式，因此这里只需要判断一个当前协议值是否命中目标集合。
        String protocol = context.getEnvironment().getProperty("netty.protocol.name", ProtocolNames.STRING);
        return Arrays.stream(protocols)
                .filter(Objects::nonNull)
                .anyMatch(protocol::equals);
    }
}
