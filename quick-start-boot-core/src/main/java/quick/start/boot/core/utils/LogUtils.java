package quick.start.boot.core.utils;

import java.util.function.Supplier;

import org.slf4j.Logger;

/**
 * 日志工具类：简化条件日志输出，避免 if (log.isDebugEnabled()) 冗余代码
 */
public class LogUtils {

    /**
     * 打印 DEBUG 日志
     */
    public static void debug(Logger log, String msg) {
        if (log.isDebugEnabled()) {
            log.debug(msg);
        }
    }

    public static void debug(Logger log, String format, Object arg) {
        if (log.isDebugEnabled()) {
            log.debug(format, arg);
        }
    }

    public static void debug(Logger log, String format, Object arg1, Object arg2) {
        if (log.isDebugEnabled()) {
            log.debug(format, arg1, arg2);
        }
    }

    public static void debug(Logger log, String format, Object... arguments) {
        if (log.isDebugEnabled()) {
            log.debug(format, arguments);
        }
    }

    /**
     * 支持 Supplier 的 DEBUG 日志（延迟计算）
     */
    public static void debug(Logger log, String format, Supplier<?> supplier) {
        if (log.isDebugEnabled()) {
            log.debug(format, supplier.get());
        }
    }

    public static void debug(Logger log, Supplier<String> messageSupplier) {
        if (log.isDebugEnabled()) {
            log.debug(messageSupplier.get());
        }
    }

    // ========== INFO ==========

    public static void info(Logger log, String msg) {
        if (log.isInfoEnabled()) {
            log.info(msg);
        }
    }

    public static void info(Logger log, String format, Object... arguments) {
        if (log.isInfoEnabled()) {
            log.info(format, arguments);
        }
    }

    public static void info(Logger log, Supplier<String> messageSupplier) {
        if (log.isInfoEnabled()) {
            log.info(messageSupplier.get());
        }
    }

    // ========== WARN ==========

    public static void warn(Logger log, String msg) {
        if (log.isWarnEnabled()) {
            log.warn(msg);
        }
    }

    public static void warn(Logger log, String format, Object... arguments) {
        if (log.isWarnEnabled()) {
            log.warn(format, arguments);
        }
    }

    public static void warn(Logger log, String format, Supplier<?> supplier) {
        if (log.isWarnEnabled()) {
            log.warn(format, supplier.get());
        }
    }

    // ========== ERROR ==========

    public static void error(Logger log, String msg) {
        log.error(msg);
    }

    public static void error(Logger log, String format, Object... arguments) {
        log.error(format, arguments);
    }

    public static void error(Logger log, String msg, Throwable t) {
        log.error(msg, t);
    }

    // ========== 带 Marker 的日志 ==========

    public static void debug(Logger log, org.slf4j.Marker marker, String format, Object... arguments) {
        if (log.isDebugEnabled(marker)) {
            log.debug(marker, format, arguments);
        }
    }

    public static void info(Logger log, org.slf4j.Marker marker, String format, Object... arguments) {
        if (log.isInfoEnabled(marker)) {
            log.info(marker, format, arguments);
        }
    }

    public static void warn(Logger log, org.slf4j.Marker marker, String format, Object... arguments) {
        if (log.isWarnEnabled(marker)) {
            log.warn(marker, format, arguments);
        }
    }

    public static void error(Logger log, org.slf4j.Marker marker, String format, Object... arguments) {
        log.error(marker, format, arguments);
    }

}