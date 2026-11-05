package quick.start.boot.excel;

import java.util.List;

@FunctionalInterface
public interface ExcelPageSource<T> {

    /** pageNumber 从 0 开始，返回不超过 pageSize 的数据；空列表结束，null 视为调用错误。 */
    List<T> fetch(long pageNumber, int pageSize);

}
