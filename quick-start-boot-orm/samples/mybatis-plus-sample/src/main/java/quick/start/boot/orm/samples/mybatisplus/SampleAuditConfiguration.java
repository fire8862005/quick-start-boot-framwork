package quick.start.boot.orm.samples.mybatisplus;

import java.time.Instant;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;

/**
 * 示例审计上下文配置。
 */
@Configuration
public class SampleAuditConfiguration {

    @Bean
    public AuditContextProvider auditContextProvider() {
        return () -> new AuditContext(2002L, Instant.now(), Map.of("sample", "mybatis-plus"));
    }

}
