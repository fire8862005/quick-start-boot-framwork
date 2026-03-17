package quick.start.boot.orm.governance.audit;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审计上下文。
 *
 * @param principal 当前操作者
 * @param timestamp 当前时间戳
 * @param attributes 额外上下文属性
 */
public record AuditContext(Object principal, Instant timestamp, Map<String, Object> attributes) {

    public AuditContext {
        if (principal == null) {
            principal = "SYSTEM";
        }
        else if (principal instanceof CharSequence charSequence && charSequence.toString().isBlank()) {
            principal = "SYSTEM";
        }
        timestamp = timestamp == null ? Instant.now() : timestamp;
        attributes = attributes == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    /**
     * 创建默认系统审计上下文。
     *
     * @return 系统上下文
     */
    public static AuditContext system() {
        return new AuditContext("SYSTEM", Instant.now(), Collections.emptyMap());
    }

}
