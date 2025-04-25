package quick.start.boot.common.orm.jpa.audit.support;

import java.time.LocalDateTime;

import org.springframework.util.ObjectUtils;

import jakarta.persistence.PreRemove;
import quick.start.boot.common.orm.core.context.GlobalUserContext;
import quick.start.boot.common.orm.jpa.audit.struct.BaseFullAuditJpaEntity;

public class LogicDeleteListener {
    
    @PreRemove
    public void preRemove(Object entity) {
        if (entity instanceof BaseFullAuditJpaEntity baseFullAuditJpaEntity) {
            LocalDateTime now = LocalDateTime.now();

            baseFullAuditJpaEntity.setDeleted(true);
            baseFullAuditJpaEntity.setDeleteTime(now);

            // 从安全上下文获取当前用户
            Long userId = GlobalUserContext.getUserContext().getUserId();
            if (ObjectUtils.isEmpty(userId)) {
                baseFullAuditJpaEntity.setDeleteBy("SYSTEM");
            }else {
                baseFullAuditJpaEntity.setDeleteBy(String.valueOf(userId));
            }

            // spring security
            // Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            // if (authentication != null && authentication.isAuthenticated()) {
            //     auditable.setDeleteBy(authentication.getName());
            // }
        }
    }
}