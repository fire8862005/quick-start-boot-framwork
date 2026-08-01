package org.dw.reliablemessage.sample.rabbitmq.consumer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * RabbitMQ 消费者示例应用。
 */
@SpringBootApplication
public class ReliableMessageRabbitmqConsumerSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReliableMessageRabbitmqConsumerSampleApplication.class, args);
    }

}
