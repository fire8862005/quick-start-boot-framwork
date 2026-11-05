package quick.start.boot.excel;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * 资源上限属于可配置的工程保护策略，不是压测性能承诺；默认面向不超过 10 万行、20MB 的常规导入。 读写同步执行，不创建线程池；批次事务、业务权限及后台任务由调用方负责。
 */
@ConfigurationProperties("quick.start.boot.excel")
public record ExcelProperties(@DefaultValue("true") boolean enabled, @DefaultValue("500") int batchSize,
        @DefaultValue("20MB") DataSize maxFileSize, @DefaultValue("100000") long maxImportRows,
        @DefaultValue("1000") int maxErrors, @DefaultValue("1000000") long maxExportRows,
        @DefaultValue("1000000") int rowsPerSheet) {

    public ExcelProperties {
        if (batchSize < 1 || maxFileSize == null || maxFileSize.toBytes() < 1 || maxImportRows < 1 || maxErrors < 1
                || maxExportRows < 1 || rowsPerSheet < 1 || rowsPerSheet > 1_000_000) {
            throw new IllegalArgumentException("Invalid Excel resource limits");
        }
    }
}
