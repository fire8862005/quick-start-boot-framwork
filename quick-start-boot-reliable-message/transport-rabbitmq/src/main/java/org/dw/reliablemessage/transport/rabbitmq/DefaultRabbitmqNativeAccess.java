package org.dw.reliablemessage.transport.rabbitmq;

import java.util.Optional;

import org.dw.reliablemessage.rabbitmq.api.nativeaccess.RabbitmqNativeAccess;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * RabbitMQ 原生访问器默认实现。
 */
public class DefaultRabbitmqNativeAccess implements RabbitmqNativeAccess {

    private final RabbitTemplate rabbitTemplate;

    private final ConnectionFactory connectionFactory;

    public DefaultRabbitmqNativeAccess(RabbitTemplate rabbitTemplate, ConnectionFactory connectionFactory) {
        this.rabbitTemplate = rabbitTemplate;
        this.connectionFactory = connectionFactory;
    }

    @Override
    public Optional<RabbitTemplate> rabbitTemplate() {
        return Optional.ofNullable(rabbitTemplate);
    }

    @Override
    public Optional<ConnectionFactory> connectionFactory() {
        return Optional.ofNullable(connectionFactory);
    }

}
