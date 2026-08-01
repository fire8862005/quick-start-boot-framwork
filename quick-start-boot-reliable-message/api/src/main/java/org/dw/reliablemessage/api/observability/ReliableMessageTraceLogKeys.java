package org.dw.reliablemessage.api.observability;

/**
 * 可靠消息结构化日志与 trace 传播字段常量。
 */
public final class ReliableMessageTraceLogKeys {

    public static final String TRACE_PARENT = "traceparent";

    public static final String TRACE_STATE = "tracestate";

    public static final String EVENT = "rm.event";

    public static final String DIGEST = "rm.digest";

    public static final String MESSAGE_KEY = "rm.messageKey";

    public static final String PUBLISHER = "rm.publisher";

    public static final String SUBSCRIPTION = "rm.subscription";

    public static final String LISTENER_ID = "rm.listenerId";

    public static final String PROVIDER = "rm.provider";

    public static final String TOPIC = "rm.topic";

    public static final String TYPE = "rm.type";

    public static final String SUBTYPE = "rm.subtype";

    public static final String GROUP = "rm.group";

    public static final String PARTITION = "rm.partition";

    public static final String OFFSET = "rm.offset";

    public static final String CURSOR = "rm.cursor";

    public static final String CODE = "rm.code";

    public static final String RESULT = "rm.result";

    private ReliableMessageTraceLogKeys() {
    }

}
