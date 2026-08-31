package org.dw.reliablemessage.core.consumer;

/**
 * 消费侧租约已丢失。
 */
final class LeaseLostException extends RuntimeException {

    LeaseLostException(String message) {
        super(message);
    }

}
