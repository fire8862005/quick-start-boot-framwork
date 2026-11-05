package quick.start.boot.excel;

import jakarta.validation.Validator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = ValidationAutoConfiguration.class)
@EnableConfigurationProperties(ExcelProperties.class)
@ConditionalOnProperty(prefix = "quick.start.boot.excel", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ExcelAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ExcelOperations.class)
    ExcelOperations excelOperations(ExcelProperties properties, Validator validator) {
        return new DefaultExcelOperations(properties, validator);
    }

}
