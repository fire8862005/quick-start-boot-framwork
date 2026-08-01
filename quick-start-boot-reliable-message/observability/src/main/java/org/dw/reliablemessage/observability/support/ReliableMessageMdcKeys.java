package org.dw.reliablemessage.observability.support;

import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;

/**
 * reliable-message 领域 MDC 键常量。
 */
public final class ReliableMessageMdcKeys {

    public static final String DIGEST = ReliableMessageTraceLogKeys.DIGEST;

    public static final String MESSAGE_KEY = ReliableMessageTraceLogKeys.MESSAGE_KEY;

    public static final String PUBLISHER = ReliableMessageTraceLogKeys.PUBLISHER;

    public static final String SUBSCRIPTION = ReliableMessageTraceLogKeys.SUBSCRIPTION;

    public static final String LISTENER_ID = ReliableMessageTraceLogKeys.LISTENER_ID;

    public static final String PROVIDER = ReliableMessageTraceLogKeys.PROVIDER;

    public static final String TOPIC = ReliableMessageTraceLogKeys.TOPIC;

    private ReliableMessageMdcKeys() {
    }

}
