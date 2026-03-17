package quick.start.boot.orm.mybatisplus;

import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link DefaultAuditMetaObjectHandler} 测试。
 */
class DefaultAuditMetaObjectHandlerTest {

    @Test
    void shouldConvertPrincipalToNumericField() {
        AuditContextProvider provider = () -> new AuditContext(123L, java.time.Instant.parse("2026-03-17T00:00:00Z"), null);
        DefaultAuditMetaObjectHandler handler = new DefaultAuditMetaObjectHandler(provider);
        DemoAuditEntity entity = new DemoAuditEntity();

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertEquals(123L, entity.getCreateBy());
        assertEquals(123L, entity.getUpdateBy());
    }

    static final class DemoAuditEntity {

        private Long createBy;

        private Long updateBy;

        private java.time.LocalDateTime createTime;

        private java.time.LocalDateTime updateTime;

        public Long getCreateBy() {
            return createBy;
        }

        public void setCreateBy(Long createBy) {
            this.createBy = createBy;
        }

        public Long getUpdateBy() {
            return updateBy;
        }

        public void setUpdateBy(Long updateBy) {
            this.updateBy = updateBy;
        }

        public java.time.LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(java.time.LocalDateTime createTime) {
            this.createTime = createTime;
        }

        public java.time.LocalDateTime getUpdateTime() {
            return updateTime;
        }

        public void setUpdateTime(java.time.LocalDateTime updateTime) {
            this.updateTime = updateTime;
        }

    }

}
