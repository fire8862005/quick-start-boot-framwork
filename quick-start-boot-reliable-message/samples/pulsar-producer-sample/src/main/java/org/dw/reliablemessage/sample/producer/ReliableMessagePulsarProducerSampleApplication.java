package org.dw.reliablemessage.sample.producer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 可靠消息 Pulsar 生产者示例应用。
 */
@SpringBootApplication
public class ReliableMessagePulsarProducerSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReliableMessagePulsarProducerSampleApplication.class, args);
    }

}
