package org.dw.reliablemessage.core.consumer;

/**
 * 消费运行时控制命令结果。
 */
public record ConsumerControlResult(Status status, String message) {

    public static ConsumerControlResult ok(String message) {
        return new ConsumerControlResult(Status.OK, message);
    }

    public static ConsumerControlResult notFound(String message) {
        return new ConsumerControlResult(Status.NOT_FOUND, message);
    }

    public static ConsumerControlResult unsupported(String message) {
        return new ConsumerControlResult(Status.UNSUPPORTED, message);
    }

    public enum Status {
        OK,
        NOT_FOUND,
        UNSUPPORTED
    }
}
