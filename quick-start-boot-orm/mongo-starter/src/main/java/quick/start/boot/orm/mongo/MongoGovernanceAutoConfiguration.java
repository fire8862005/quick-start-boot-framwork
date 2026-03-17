package quick.start.boot.orm.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * Mongo 治理自动配置。
 */
@AutoConfiguration
@ConditionalOnClass(AuditorAware.class)
@EnableMongoAuditing(auditorAwareRef = "quickStartOrmMongoAuditorAware")
public class MongoGovernanceAutoConfiguration {

    @Bean("quickStartOrmMongoAuditorAware")
    @ConditionalOnMissingBean(name = "quickStartOrmMongoAuditorAware")
    public AuditorAware<Object> quickStartOrmMongoAuditorAware(AuditContextProvider auditContextProvider) {
        return () -> Optional.ofNullable(auditContextProvider.currentAuditContext().principal());
    }

    @Bean
    @ConditionalOnMissingBean(name = "mongoPersistenceErrorDescriptorResolver")
    public PersistenceErrorDescriptorResolver mongoPersistenceErrorDescriptorResolver() {
        return new MongoPersistenceErrorDescriptorResolver();
    }

}
