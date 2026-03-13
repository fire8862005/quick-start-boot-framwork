package org.dw.netty.common.condition;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;

import org.dw.netty.common.constant.ProtocolNames;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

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
        String protocol = context.getEnvironment().getProperty("netty.protocol", ProtocolNames.STRING);
        return Arrays.stream(protocols)
                .filter(Objects::nonNull)
                .anyMatch(protocol::equals);
    }
}
