package quick.start.boot.orm.governance.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一持久化错误描述。
 *
 * @param errorCode 错误码
 * @param category 错误分类
 * @param retryable 是否建议重试
 * @param message 错误说明
 * @param source 来源组件
 * @param context 附加上下文
 */
public record PersistenceErrorDescriptor(String errorCode, PersistenceErrorCategory category, boolean retryable,
        String message, String source, Map<String, Object> context) {

    public PersistenceErrorDescriptor {
        context = context == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(context));
        source = source == null || source.isBlank() ? "unknown" : source;
        message = message == null ? "" : message;
        errorCode = errorCode == null || errorCode.isBlank() ? "PERSISTENCE_UNKNOWN" : errorCode;
        category = category == null ? PersistenceErrorCategory.UNKNOWN : category;
    }

    /**
     * 创建未知错误描述。
     *
     * @param throwable 原始异常
     * @return 未知错误描述
     */
    public static PersistenceErrorDescriptor unknown(Throwable throwable) {
        return new PersistenceErrorDescriptor("PERSISTENCE_UNKNOWN", PersistenceErrorCategory.UNKNOWN, false,
                throwable == null ? "unknown persistence error" : throwable.getMessage(), "unknown", Map.of());
    }

}
