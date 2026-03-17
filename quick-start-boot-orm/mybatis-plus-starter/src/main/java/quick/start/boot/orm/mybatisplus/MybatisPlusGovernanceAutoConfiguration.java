package quick.start.boot.orm.mybatisplus;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import quick.start.boot.orm.governance.audit.AuditContextProvider;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * MyBatis Plus 治理自动配置。
 */
@AutoConfiguration
@ConditionalOnClass(MybatisPlusInterceptor.class)
public class MybatisPlusGovernanceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MybatisPlusInterceptor quickStartOrmMybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean
    public MetaObjectHandler quickStartOrmMetaObjectHandler(AuditContextProvider auditContextProvider) {
        return new DefaultAuditMetaObjectHandler(auditContextProvider);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mybatisPlusPersistenceErrorDescriptorResolver")
    public PersistenceErrorDescriptorResolver mybatisPlusPersistenceErrorDescriptorResolver() {
        return new MybatisPlusPersistenceErrorDescriptorResolver();
    }

}
