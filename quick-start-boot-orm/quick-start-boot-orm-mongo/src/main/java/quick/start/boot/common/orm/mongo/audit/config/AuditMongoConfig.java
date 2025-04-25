package quick.start.boot.common.orm.mongo.audit.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.util.ObjectUtils;

import quick.start.boot.common.orm.core.context.GlobalUserContext;


@Configuration
@EnableMongoAuditing // 启用Mongo审计
public class AuditMongoConfig {
    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> {
            // 从安全上下文获取当前用户
            Long userId = GlobalUserContext.getUserContext().getUserId();
            if (ObjectUtils.isEmpty(userId)) {
                return Optional.of("SYSTEM");
            }
            return Optional.of(String.valueOf(userId));

            // spring security
            // Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            // if (authentication == null || !authentication.isAuthenticated()) {
            //     return Optional.empty();
            // }
            // return Optional.of(authentication.getName());
        };
    }


}
