package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

class ExcelAutoConfigurationTest {

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class, ExcelAutoConfiguration.class));
    }

    @Test
    void discoversFromExternalApplicationWithoutWebOrUpload() {
        new ApplicationContextRunner().withUserConfiguration(ExternalApplication.class)
            .withClassLoader(
                    new FilteredClassLoader("org.springframework.web", "jakarta.servlet", "quick.start.boot.upload"))
            .run(context -> assertThat(context).hasNotFailed().hasSingleBean(ExcelOperations.class));
    }

    @Test
    void bindsDefaultsAndOverrides() {
        runner().run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(ExcelOperations.class);
            assertThat(context.getBean(ExcelProperties.class))
                .isEqualTo(new ExcelProperties(true, 500, DataSize.ofMegabytes(20), 100000, 1000, 1000000, 1000000));
        });
        runner()
            .withPropertyValues("quick.start.boot.excel.batch-size=2", "quick.start.boot.excel.max-file-size=4MB",
                    "quick.start.boot.excel.max-import-rows=30", "quick.start.boot.excel.max-errors=5",
                    "quick.start.boot.excel.max-export-rows=40", "quick.start.boot.excel.rows-per-sheet=10")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(ExcelProperties.class))
                    .isEqualTo(new ExcelProperties(true, 2, DataSize.ofMegabytes(4), 30, 5, 40, 10));
            });
    }

    @Test
    void supportsDisablingAndCustomOperations() {
        runner().withPropertyValues("quick.start.boot.excel.enabled=false")
            .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ExcelOperations.class));
        ExcelOperations custom = (ExcelOperations) Proxy.newProxyInstance(ExcelOperations.class.getClassLoader(),
                new Class<?>[] { ExcelOperations.class }, (proxy, method, args) -> null);
        runner().withBean(ExcelOperations.class, () -> custom).run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(ExcelOperations.class);
            assertThat(context.getBean(ExcelOperations.class)).isSameAs(custom);
        });
    }

    @Test
    void invalidResourceLimitsFailAtStartup() {
        for (String setting : new String[] { "batch-size=0", "max-file-size=0B", "max-import-rows=0", "max-errors=0",
                "max-export-rows=0", "rows-per-sheet=1000001" }) {
            runner().withPropertyValues("quick.start.boot.excel." + setting)
                .run(context -> assertThat(context).hasFailed());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ExternalApplication {

    }

}
