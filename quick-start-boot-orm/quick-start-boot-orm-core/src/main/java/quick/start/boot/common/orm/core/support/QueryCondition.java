package quick.start.boot.common.orm.core.support;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;

import lombok.Getter;

@Getter
public class QueryCondition implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    // Getter 方法
    private final Object value;
    private final MatchType matchType;
    // 私有构造函数
    private QueryCondition(Object value, MatchType matchType) {
        this.value = value;
        this.matchType = matchType;
    }

    // 静态工厂方法 - 精确匹配
    public static QueryCondition equal(Object value) {
        return new QueryCondition(value, MatchType.EQUAL);
    }

    // 静态工厂方法 - 模糊匹配
    public static QueryCondition like(String value) {
        return new QueryCondition(value, MatchType.LIKE);
    }

    // 静态工厂方法 - 前缀匹配
    public static QueryCondition startsWith(String value) {
        return new QueryCondition(value, MatchType.STARTS_WITH);
    }

    // 静态工厂方法 - 后缀匹配
    public static QueryCondition endsWith(String value) {
        return new QueryCondition(value, MatchType.ENDS_WITH);
    }

    // 静态工厂方法 - 集合匹配
    public static QueryCondition in(Collection<?> values) {
        return new QueryCondition(values, MatchType.IN);
    }

    // 静态工厂方法 - 范围匹配
    public static <T extends Comparable<T>> QueryCondition range(T min, T max) {
        return new QueryCondition(new RangeValue<>(min, max), MatchType.RANGE);
    }

    // 大于
    public static <T extends Comparable<T>> QueryCondition gt(T value) {
        return new QueryCondition(value, MatchType.GT);
    }

    // 大于等于
    public static <T extends Comparable<T>> QueryCondition gte(T value) {
        return new QueryCondition(value, MatchType.GTE);
    }

    // 小于
    public static <T extends Comparable<T>> QueryCondition lt(T value) {
        return new QueryCondition(value, MatchType.LT);
    }

    // 小于等于
    public static <T extends Comparable<T>> QueryCondition lte(T value) {
        return new QueryCondition(value, MatchType.LTE);
    }

    // 不等于
    public static QueryCondition notEqual(Object value) {
        return new QueryCondition(value, MatchType.NOT_EQUAL);
    }

    // 重写 toString 方法，方便调试
    @Override
    public String toString() {
        return "QueryCondition{" +
                "value=" + value +
                ", matchType=" + matchType +
                '}';
    }

    // 查询类型枚举
    public enum MatchType {
        EQUAL,       // 精确匹配
        LIKE,       // 模糊匹配
        STARTS_WITH, // 前缀匹配
        ENDS_WITH,   // 后缀匹配
        IN,          // 包含
        RANGE,       // 范围
        GT,          // 大于
        GTE,         // 大于等于
        LT,          // 小于
        LTE,         // 小于等于
        NOT_EQUAL    // 不等于
    }

    // 内部类 - 范围值
    @Getter
    public static class RangeValue<T extends Comparable<T>> {
        private final T min;
        private final T max;

        public RangeValue(T min, T max) {
            this.min = min;
            this.max = max;
        }

    }
}
