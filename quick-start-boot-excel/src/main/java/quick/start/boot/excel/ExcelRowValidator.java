package quick.start.boot.excel;

import java.util.List;

@FunctionalInterface
public interface ExcelRowValidator<T> {

    /** 只对通过字段约束的行调用。无错误返回空列表；抛出异常表示处理失败并立即中止。 */
    List<ExcelViolation> validate(ExcelRow<T> row);

}
