package quick.start.boot.common.orm.core.support;

import java.util.Map;
import java.util.function.Function;

/**
 * 查询条件构建器接口
 *
 * @param <T> 实体类型
 */
public interface QueryConditionBuilder<T> {

    /**
     * 添加查询条件（方法引用方式）
     */
    QueryConditionBuilder<T> addCondition(SFunction<T, ?> getter, QueryCondition condition);

    /**
     * 添加查询条件（字段名字符串方式）
     */
    QueryConditionBuilder<T> addCondition(String fieldName, QueryCondition condition);

    /**
     * 设置分页参数
     */
    QueryConditionBuilder<T> page(int pageNumber, int pageSize);

    /**
     * 设置排序参数（方法引用方式）
     */
    QueryConditionBuilder<T> sortBy(SFunction<T, ?> getter, boolean ascending);

    /**
     * 设置排序参数（字段名字符串方式）
     */
    QueryConditionBuilder<T> sortBy(String fieldName, boolean ascending);

    /**
     * 构建查询参数Map
     */
    Map<String, Object> buildParams();

    /**
     * 执行查询
     */
    default <R> R execute(Function<Map<String, Object>, R> queryExecutor) {
        return queryExecutor.apply(buildParams());
    }
}