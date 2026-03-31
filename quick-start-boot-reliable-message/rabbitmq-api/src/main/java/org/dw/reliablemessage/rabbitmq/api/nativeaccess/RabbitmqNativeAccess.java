package org.dw.reliablemessage.rabbitmq.api.nativeaccess;

import java.util.Optional;

import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * RabbitMQ 原生访问器。
 */
public interface RabbitmqNativeAccess {

    /**
     * 获取原生 RabbitTemplate。
     *
     * @return RabbitTemplate；当前 starter 未暴露时返回空
     */
    Optional<RabbitTemplate> rabbitTemplate();

    /**
     * 获取原生连接工厂。
     *
     * @return ConnectionFactory；当前 starter 未暴露时返回空
     */
    Optional<ConnectionFactory> connectionFactory();
}
