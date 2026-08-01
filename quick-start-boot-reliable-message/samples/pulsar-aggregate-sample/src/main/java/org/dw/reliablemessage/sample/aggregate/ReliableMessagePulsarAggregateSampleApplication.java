package org.dw.reliablemessage.sample.aggregate;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Pulsar 收发一体示例应用。
 */
@SpringBootApplication
public class ReliableMessagePulsarAggregateSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReliableMessagePulsarAggregateSampleApplication.class, args);
    }

}
