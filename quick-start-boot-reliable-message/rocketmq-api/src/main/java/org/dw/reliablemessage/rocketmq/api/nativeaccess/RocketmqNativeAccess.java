package org.dw.reliablemessage.rocketmq.api.nativeaccess;

import java.util.Optional;

import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.apache.rocketmq.spring.core.RocketMQTemplate;

/**
 * RocketMQ 原生访问器。
 */
public interface RocketmqNativeAccess {

    /**
     * 获取原生 RocketMQTemplate。
     *
     * @return RocketMQTemplate；当前 starter 未暴露时返回空
     */
    Optional<RocketMQTemplate> rocketMQTemplate();

    /**
     * 获取 RocketMQ 客户端基础配置。
     *
     * @return RocketMQProperties；当前 starter 未暴露时返回空
     */
    Optional<RocketMQProperties> rocketMQProperties();
}
