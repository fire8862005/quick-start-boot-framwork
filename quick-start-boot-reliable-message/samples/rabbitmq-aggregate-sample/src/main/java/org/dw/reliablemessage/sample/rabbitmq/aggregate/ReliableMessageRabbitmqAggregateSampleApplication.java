package org.dw.reliablemessage.sample.rabbitmq.aggregate;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * RabbitMQ 收发一体示例应用。
 */
@SpringBootApplication
public class ReliableMessageRabbitmqAggregateSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReliableMessageRabbitmqAggregateSampleApplication.class, args);
    }

}
