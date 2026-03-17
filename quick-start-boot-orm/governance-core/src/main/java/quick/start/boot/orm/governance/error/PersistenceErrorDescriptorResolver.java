package quick.start.boot.orm.governance.error;

import java.util.Optional;

/**
 * 持久化错误描述解析器。
 */
public interface PersistenceErrorDescriptorResolver {

    /**
     * 尝试解析错误描述。
     *
     * @param throwable 原始异常
     * @return 匹配到的错误描述
     */
    Optional<PersistenceErrorDescriptor> resolve(Throwable throwable);

}
