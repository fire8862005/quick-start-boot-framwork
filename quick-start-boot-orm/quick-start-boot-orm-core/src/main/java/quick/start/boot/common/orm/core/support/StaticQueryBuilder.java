package quick.start.boot.common.orm.core.support;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基于编译期常量的查询条件构建器
 */
public class StaticQueryBuilder<T> implements QueryConditionBuilder<T> {
    private final Map<String, Object> conditions = new LinkedHashMap<>();
    private Integer pageNumber;
    private Integer pageSize;
    private String sortBy;
    private Boolean sortAsc;

    @Override
    public StaticQueryBuilder<T> addCondition(String fieldName, QueryCondition condition) {
        conditions.put(fieldName, condition);
        return this;
    }

    // 不支持方法引用方式
    @Override
    public QueryConditionBuilder<T> addCondition(SFunction<T, ?> getter, QueryCondition condition) {
        throw new UnsupportedOperationException("StaticQueryBuilder不支持方法引用方式");
    }

    @Override
    public StaticQueryBuilder<T> page(int pageNumber, int pageSize) {
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        return this;
    }

    @Override
    public StaticQueryBuilder<T> sortBy(String fieldName, boolean ascending) {
        this.sortBy = fieldName;
        this.sortAsc = ascending;
        return this;
    }

    // 不支持方法引用方式
    @Override
    public QueryConditionBuilder<T> sortBy(SFunction<T, ?> getter, boolean ascending) {
        throw new UnsupportedOperationException("StaticQueryBuilder不支持方法引用方式");
    }

    @Override
    public Map<String, Object> buildParams() {
        Map<String, Object> params = new HashMap<>(conditions);
        if (pageNumber != null && pageSize != null) {
            params.put("pageNumber", pageNumber);
            params.put("pageSize", pageSize);
        }
        if (sortBy != null) {
            params.put("sortBy", sortBy);
            params.put("sortAsc", sortAsc != null ? sortAsc : true);
        }
        return params;
    }
}