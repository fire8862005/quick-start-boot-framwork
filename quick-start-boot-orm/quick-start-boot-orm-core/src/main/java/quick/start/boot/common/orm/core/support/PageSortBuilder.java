package quick.start.boot.common.orm.core.support;

import java.util.HashMap;
import java.util.Map;

public class PageSortBuilder {
    private Integer pageNumber;
    private Integer pageSize;
    private String sortBy;
    private Boolean sortAsc;

    public PageSortBuilder page(int pageNumber, int pageSize) {
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        return this;
    }

    public PageSortBuilder sortBy(String field, boolean ascending) {
        this.sortBy = field;
        this.sortAsc = ascending;
        return this;
    }

    public Map<String, Object> build() {
        Map<String, Object> params = new HashMap<>();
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