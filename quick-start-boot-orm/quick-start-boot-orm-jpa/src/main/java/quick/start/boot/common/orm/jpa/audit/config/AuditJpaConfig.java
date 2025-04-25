package quick.start.boot.common.orm.jpa.audit.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.util.ObjectUtils;

import quick.start.boot.common.orm.core.context.GlobalUserContext;


@Configuration
@EnableJpaAuditing // 启用JPA审计
public class AuditJpaConfig {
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
