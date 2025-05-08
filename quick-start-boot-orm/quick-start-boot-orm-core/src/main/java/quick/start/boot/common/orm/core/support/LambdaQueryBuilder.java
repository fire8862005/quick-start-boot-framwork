package quick.start.boot.common.orm.core.support;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基于方法引用的查询条件构建器
 */
public class LambdaQueryBuilder<T> implements QueryConditionBuilder<T> {
    private final Map<String, Object> conditions = new LinkedHashMap<>();
    private Integer pageNumber;
    private Integer pageSize;
    private String sortBy;
    private Boolean sortAsc;

    public LambdaQueryBuilder() {
    }

    @Override
    public LambdaQueryBuilder<T> addCondition(SFunction<T, ?> getter, QueryCondition condition) {
        String fieldName = LambdaMetaCache.getFieldName(getter);
        conditions.put(fieldName, condition);
        return this;
    }

    @Override
    public LambdaQueryBuilder<T> addCondition(String fieldName, QueryCondition condition) {
        throw new UnsupportedOperationException("LambdaQueryBuilder不支持常量引用方式");
    }

    @Override
    public LambdaQueryBuilder<T> page(int pageNumber, int pageSize) {
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        return this;
    }

    @Override
    public LambdaQueryBuilder<T> sortBy(SFunction<T, ?> getter, boolean ascending) {
        this.sortBy = LambdaMetaCache.getFieldName(getter);
        this.sortAsc = ascending;
        return this;
    }

    @Override
    public LambdaQueryBuilder<T> sortBy(String fieldName, boolean ascending) {
        this.sortBy = fieldName;
        this.sortAsc = ascending;
        return this;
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