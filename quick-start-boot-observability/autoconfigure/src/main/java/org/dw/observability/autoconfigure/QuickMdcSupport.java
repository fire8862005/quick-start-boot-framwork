package org.dw.observability.autoconfigure;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.MDC;

/**
 * 平台级 MDC 关联工具。
 */
public class QuickMdcSupport {

    private final boolean enabled;

    public QuickMdcSupport(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 在当前线程注入一组 MDC 键值，返回可关闭作用域。
     *
     * @param values 要注入的键值
     * @return MDC 作用域
     */
    public MdcScope open(Map<String, String> values) {
        if (!enabled || values == null || values.isEmpty()) {
            return NoopMdcScope.INSTANCE;
        }
        List<MDC.MDCCloseable> closeables = new ArrayList<>();
        values.forEach((key, value) -> {
            if (key != null && !key.isBlank() && value != null && !value.isBlank()) {
                closeables.add(MDC.putCloseable(key.trim(), value.trim()));
            }
        });
        return () -> closeables.forEach(MDC.MDCCloseable::close);
    }

    /**
     * MDC 作用域。
     */
    @FunctionalInterface
    public interface MdcScope extends AutoCloseable {

        @Override
        void close();
    }

    private enum NoopMdcScope implements MdcScope {
        INSTANCE;

        @Override
        public void close() {
        }
    }
}
