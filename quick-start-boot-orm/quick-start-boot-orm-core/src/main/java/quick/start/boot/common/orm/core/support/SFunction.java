package quick.start.boot.common.orm.core.support;

import java.io.Serializable;
import java.util.function.Function;

@FunctionalInterface
public interface SFunction<T, R> extends Function<T, R>, Serializable {
    // 标记为可序列化，确保能获取SerializedLambda
}