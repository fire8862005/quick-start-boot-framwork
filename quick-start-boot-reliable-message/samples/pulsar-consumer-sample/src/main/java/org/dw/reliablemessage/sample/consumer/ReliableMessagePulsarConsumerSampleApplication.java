package org.dw.reliablemessage.sample.consumer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 可靠消息 Pulsar 消费者示例应用。
 */
@SpringBootApplication
public class ReliableMessagePulsarConsumerSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReliableMessagePulsarConsumerSampleApplication.class, args);
    }

}
