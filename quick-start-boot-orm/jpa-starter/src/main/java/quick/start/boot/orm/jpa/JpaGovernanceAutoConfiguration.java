package quick.start.boot.orm.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * JPA 治理自动配置。
 */
@AutoConfiguration
@ConditionalOnClass(AuditorAware.class)
@EnableJpaAuditing(auditorAwareRef = "quickStartOrmJpaAuditorAware")
public class JpaGovernanceAutoConfiguration {

    @Bean("quickStartOrmJpaAuditorAware")
    @ConditionalOnMissingBean(name = "quickStartOrmJpaAuditorAware")
    public AuditorAware<Object> quickStartOrmJpaAuditorAware(AuditContextProvider auditContextProvider) {
        return () -> Optional.ofNullable(auditContextProvider.currentAuditContext().principal());
    }

    @Bean
    @ConditionalOnMissingBean(name = "jpaPersistenceErrorDescriptorResolver")
    public PersistenceErrorDescriptorResolver jpaPersistenceErrorDescriptorResolver() {
        return new JpaPersistenceErrorDescriptorResolver();
    }

}
