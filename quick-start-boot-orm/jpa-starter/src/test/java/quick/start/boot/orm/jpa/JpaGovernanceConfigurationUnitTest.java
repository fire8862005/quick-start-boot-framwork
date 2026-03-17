package quick.start.boot.orm.jpa;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AuditorAware;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JPA 治理配置单元测试。
 */
class JpaGovernanceConfigurationUnitTest {

    @Test
    void shouldReturnNumericPrincipalFromAuditorAware() {
        JpaGovernanceAutoConfiguration configuration = new JpaGovernanceAutoConfiguration();
        AuditContextProvider provider = () -> new AuditContext(123L, null, null);

        AuditorAware<Object> auditorAware = configuration.quickStartOrmJpaAuditorAware(provider);

        assertThat(auditorAware.getCurrentAuditor()).contains(123L);
    }

    @Test
    void shouldCreateResolver() {
        JpaGovernanceAutoConfiguration configuration = new JpaGovernanceAutoConfiguration();

        PersistenceErrorDescriptorResolver resolver = configuration.jpaPersistenceErrorDescriptorResolver();

        assertThat(resolver).isNotNull();
    }

}
