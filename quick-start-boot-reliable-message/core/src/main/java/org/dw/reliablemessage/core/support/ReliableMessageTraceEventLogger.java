package org.dw.reliablemessage.core.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * 可靠消息结构化业务事件日志工具。
 */
public final class ReliableMessageTraceEventLogger {

    private static final Logger LOGGER = LoggerFactory.getLogger("org.dw.reliablemessage.trace");

    private ReliableMessageTraceEventLogger() {
    }

    public static void info(String event, Map<String, ?> fields, String message) {
        try (MdcScope ignored = open(event, fields)) {
            LOGGER.info(message);
        }
    }

    public static void warn(String event, Map<String, ?> fields, String message) {
        try (MdcScope ignored = open(event, fields)) {
            LOGGER.warn(message);
        }
    }

    public static void error(String event, Map<String, ?> fields, String message, Throwable throwable) {
        try (MdcScope ignored = open(event, fields)) {
            LOGGER.error(message, throwable);
        }
    }

    private static MdcScope open(String event, Map<String, ?> fields) {
        List<MDC.MDCCloseable> closeables = new ArrayList<>();
        if (event != null && !event.isBlank()) {
            closeables.add(MDC.putCloseable(ReliableMessageTraceLogKeys.EVENT, event));
        }
        if (fields != null && !fields.isEmpty()) {
            fields.forEach((key, value) -> {
                if (key != null && !key.isBlank() && value != null) {
                    String text = String.valueOf(value).trim();
                    if (!text.isBlank()) {
                        closeables.add(MDC.putCloseable(key, text));
                    }
                }
            });
        }
        return () -> closeables.forEach(MDC.MDCCloseable::close);
    }

    @FunctionalInterface
    private interface MdcScope extends AutoCloseable {

        @Override
        void close();

    }

}
