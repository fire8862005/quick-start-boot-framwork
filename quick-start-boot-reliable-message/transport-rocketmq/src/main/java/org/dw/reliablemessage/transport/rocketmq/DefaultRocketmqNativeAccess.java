package org.dw.reliablemessage.transport.rocketmq;

import java.util.Optional;

import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.dw.reliablemessage.rocketmq.api.nativeaccess.RocketmqNativeAccess;

/**
 * RocketMQ 原生访问器默认实现。
 */
public class DefaultRocketmqNativeAccess implements RocketmqNativeAccess {

    private final RocketMQTemplate rocketMQTemplate;
    private final RocketMQProperties rocketMQProperties;

    public DefaultRocketmqNativeAccess(RocketMQTemplate rocketMQTemplate,
                                       RocketMQProperties rocketMQProperties) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.rocketMQProperties = rocketMQProperties;
    }

    @Override
    public Optional<RocketMQTemplate> rocketMQTemplate() {
        return Optional.ofNullable(rocketMQTemplate);
    }

    @Override
    public Optional<RocketMQProperties> rocketMQProperties() {
        return Optional.ofNullable(rocketMQProperties);
    }
}
