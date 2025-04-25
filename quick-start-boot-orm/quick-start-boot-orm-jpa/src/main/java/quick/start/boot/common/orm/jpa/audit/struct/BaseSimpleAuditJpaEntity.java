package quick.start.boot.common.orm.jpa.audit.struct;

import java.io.Serializable;
import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import lombok.Getter;
import lombok.Setter;

/**
 * BaseSimpleAuditEntity定义了一个实体类的基本审计信息，包括创建时间、创建者、更新时间、更新者。
 * 实现该接口的类将自动拥有这些审计信息，便于追踪实体类的操作历史。
 */
@Getter
@Setter
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseSimpleAuditJpaEntity  implements Serializable {

    @CreatedDate
    @Column(name = "create_time")
    private LocalDateTime createTime;

    @CreatedBy
    @Column(name = "create_by")
    private String createBy;

    @LastModifiedDate
    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @LastModifiedBy
    @Column(name = "update_by")
    private String updateBy;

}
