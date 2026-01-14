package org.dw.netty.common.support;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.dw.netty.common.constant.ChannelAttributes;
import org.slf4j.MDC;

import io.netty.channel.ChannelHandlerContext;

public final class MdcUtils {

    private static final String TRACE_ID_KEY = ChannelAttributes.TRACE_ID.name();
    private static final String CONNECTION_ID_KEY = ChannelAttributes.CONNECTION_ID.name();

    private MdcUtils() {
        // 工具类，禁止实例化
    }

    /**
     * 在当前线程 MDC 中注入连接上下文，并执行操作
     *
     * @param ctx    ChannelHandlerContext（用于获取 Channel Attributes）
     * @param action 要执行的操作（通常是日志记录或业务逻辑）
     */
    public static void withConnectionContext(ChannelHandlerContext ctx, Runnable action) {
        String connId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>();
        try {
            if (connId != null) {
                closeables.add(MDC.putCloseable(CONNECTION_ID_KEY, connId));
            }
            action.run();
        } finally {
            closeables.forEach(c -> {
                try {
                    c.close();
                    // 使用异步线程时再开启
                } catch (Exception ignored) {
                    // 忽略清理异常，避免掩盖主逻辑异常
                }
            });
        }
    }

    /**
     * 在当前线程 MDC 中注入连接上下文，并执行操作
     *
     * @param ctx    ChannelHandlerContext（用于获取 Channel Attributes）
     * @param action 要执行的操作（通常是日志记录或业务逻辑）
     */
    public static void withTraceContext(ChannelHandlerContext ctx, Runnable action) {
        String traceId = ctx.channel().attr(ChannelAttributes.TRACE_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>();
        try {
            if (traceId != null) {
                closeables.add(MDC.putCloseable(TRACE_ID_KEY, traceId));
                // 使用异步线程时再开启
                // TTLContext.put(TRACE_ID_KEY, traceId);
            }
            action.run();
        } finally {
            ctx.channel().attr(ChannelAttributes.TRACE_ID).set(null);
            closeables.forEach(c -> {
                try {
                    c.close();
                    // 使用异步线程时再开启
                    // TTLContext.remove(TRACE_ID_KEY);
                } catch (Exception ignored) {
                    // 忽略清理异常，避免掩盖主逻辑异常
                }
            });
        }
    }

    /**
     * 支持带返回值的版本（适用于需要返回结果的场景）
     */
    public static <T> T withConnectionContext(ChannelHandlerContext ctx, Supplier<T> supplier) {
        String connId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>(2);
        try {
            if (connId != null) {
                closeables.add(MDC.putCloseable(CONNECTION_ID_KEY, connId));
            }
            return supplier.get();
        } finally {
            closeables.forEach(c -> {
                try {
                    c.close();
                } catch (Exception ignored) {
                }
            });
        }
    }

    /**
     * 支持带返回值的版本（适用于需要返回结果的场景）
     */
    public static <T> T withTraceContext(ChannelHandlerContext ctx, Supplier<T> supplier) {
        String traceId = ctx.channel().attr(ChannelAttributes.TRACE_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>(2);
        try {
            if (traceId != null) {
                closeables.add(MDC.putCloseable(TRACE_ID_KEY, traceId));
                // 使用异步线程时再开启
                // TTLContext.put(TRACE_ID_KEY, traceId);
            }
            return supplier.get();
        } finally {
            ctx.channel().attr(ChannelAttributes.TRACE_ID).set(null);
            closeables.forEach(c -> {
                try {
                    c.close();
                    // 使用异步线程时再开启
                    // TTLContext.remove(TRACE_ID_KEY);
                } catch (Exception ignored) {
                }
            });
        }
    }

    /**
     * 在当前线程 MDC 中注入连接上下文，并执行操作
     *
     * @param ctx    ChannelHandlerContext（用于获取 Channel Attributes）
     * @param action 要执行的操作（通常是日志记录或业务逻辑）
     */
    public static void withContext(ChannelHandlerContext ctx, Runnable action) {
        String connId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        String traceId = ctx.channel().attr(ChannelAttributes.TRACE_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>();
        try {
            if (connId != null) {
                closeables.add(MDC.putCloseable(CONNECTION_ID_KEY, connId));
            }
            if (traceId != null) {
                closeables.add(MDC.putCloseable(TRACE_ID_KEY, traceId));
            }
            action.run();
        } finally {
            closeables.forEach(c -> {
                try {
                    c.close();
                    // 使用异步线程时再开启
                } catch (Exception ignored) {
                    // 忽略清理异常，避免掩盖主逻辑异常
                }
            });
        }
    }

    /**
     * 支持带返回值的版本（适用于需要返回结果的场景）
     */
    public static <T> T withContext(ChannelHandlerContext ctx, Supplier<T> supplier) {
        String connId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        String traceId = ctx.channel().attr(ChannelAttributes.TRACE_ID).get();

        List<AutoCloseable> closeables = new ArrayList<>(2);
        try {
            if (connId != null) {
                closeables.add(MDC.putCloseable(CONNECTION_ID_KEY, connId));
            }

            if (traceId != null) {
                closeables.add(MDC.putCloseable(TRACE_ID_KEY, traceId));
                // 使用异步线程时再开启
                // TTLContext.put(TRACE_ID_KEY, traceId);
            }
            return supplier.get();
        } finally {
            closeables.forEach(c -> {
                try {
                    c.close();
                    // 使用异步线程时再开启
                    // TTLContext.remove(TRACE_ID_KEY);
                } catch (Exception ignored) {
                }
            });
        }
    }

}