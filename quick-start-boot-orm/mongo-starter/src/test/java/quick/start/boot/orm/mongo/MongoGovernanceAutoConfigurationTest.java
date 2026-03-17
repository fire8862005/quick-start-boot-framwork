package quick.start.boot.orm.mongo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.AuditorAware;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.config.PersistenceGovernanceAutoConfiguration;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MongoGovernanceAutoConfiguration} 测试。
 */
class MongoGovernanceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner().withConfiguration(
            AutoConfigurations.of(PersistenceGovernanceAutoConfiguration.class, MongoGovernanceAutoConfiguration.class))
            .withBean(AuditContextProvider.class, () -> () -> new AuditContext(456L, null, null));

    @Test
    void shouldRegisterMongoGovernanceBeans() {
        contextRunner.run(context -> {
            assertThat(context).hasBean("quickStartOrmMongoAuditorAware");
            assertThat(context).hasSingleBean(PersistenceErrorDescriptorResolver.class);
            assertThat(context).getBean("quickStartOrmMongoAuditorAware", AuditorAware.class).isNotNull();
            assertThat(context.getBean("quickStartOrmMongoAuditorAware", AuditorAware.class).getCurrentAuditor()).contains(456L);
        });
    }

}
