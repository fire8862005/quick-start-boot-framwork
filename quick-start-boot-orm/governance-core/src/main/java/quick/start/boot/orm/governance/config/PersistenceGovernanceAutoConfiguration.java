package quick.start.boot.orm.governance.config;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.CompositePersistenceErrorDescriptorResolver;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * 持久化治理公共自动配置。
 */
@AutoConfiguration
public class PersistenceGovernanceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AuditContextProvider auditContextProvider() {
        return AuditContext::system;
    }

    @Bean
    @ConditionalOnMissingBean
    public CompositePersistenceErrorDescriptorResolver compositePersistenceErrorDescriptorResolver(
            ObjectProvider<PersistenceErrorDescriptorResolver> resolvers) {
        List<PersistenceErrorDescriptorResolver> resolverList = resolvers.orderedStream().toList();
        return new CompositePersistenceErrorDescriptorResolver(resolverList);
    }

}
