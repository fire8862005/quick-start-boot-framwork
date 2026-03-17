package quick.start.boot.orm.governance.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.CompositePersistenceErrorDescriptorResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PersistenceGovernanceAutoConfiguration} 测试。
 */
class PersistenceGovernanceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PersistenceGovernanceAutoConfiguration.class));

    @Test
    void shouldRegisterDefaultGovernanceBeans() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(AuditContextProvider.class);
            assertThat(context).hasSingleBean(CompositePersistenceErrorDescriptorResolver.class);
        });
    }

}
