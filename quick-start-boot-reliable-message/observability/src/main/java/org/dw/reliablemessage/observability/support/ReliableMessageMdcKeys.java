package org.dw.reliablemessage.observability.support;

/**
 * reliable-message 领域 MDC 键常量。
 */
public final class ReliableMessageMdcKeys {

    public static final String DIGEST = "rm.digest";
    public static final String MESSAGE_KEY = "rm.messageKey";
    public static final String PUBLISHER = "rm.publisher";
    public static final String SUBSCRIPTION = "rm.subscription";
    public static final String LISTENER_ID = "rm.listenerId";
    public static final String PROVIDER = "rm.provider";
    public static final String TOPIC = "rm.topic";

    private ReliableMessageMdcKeys() {
    }
}
