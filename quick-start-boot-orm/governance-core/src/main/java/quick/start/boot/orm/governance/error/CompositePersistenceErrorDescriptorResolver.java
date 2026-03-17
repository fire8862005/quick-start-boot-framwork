package quick.start.boot.orm.governance.error;

import java.util.List;
import java.util.Optional;

/**
 * 链式错误解析器。
 */
public class CompositePersistenceErrorDescriptorResolver {

    private final List<PersistenceErrorDescriptorResolver> resolvers;

    public CompositePersistenceErrorDescriptorResolver(List<PersistenceErrorDescriptorResolver> resolvers) {
        this.resolvers = List.copyOf(resolvers);
    }

    /**
     * 尝试解析错误描述。
     *
     * @param throwable 原始异常
     * @return 匹配到的错误描述
     */
    public Optional<PersistenceErrorDescriptor> resolve(Throwable throwable) {
        for (PersistenceErrorDescriptorResolver resolver : resolvers) {
            Optional<PersistenceErrorDescriptor> descriptor = resolver.resolve(throwable);
            if (descriptor.isPresent()) {
                return descriptor;
            }
        }
        return Optional.empty();
    }

    /**
     * 解析错误描述，未命中时返回统一未知描述。
     *
     * @param throwable 原始异常
     * @return 错误描述
     */
    public PersistenceErrorDescriptor resolveOrUnknown(Throwable throwable) {
        return resolve(throwable).orElseGet(() -> PersistenceErrorDescriptor.unknown(throwable));
    }

}
