package quick.start.boot.orm.mybatisplus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;

import org.apache.ibatis.reflection.MetaObject;
import org.springframework.core.convert.support.DefaultConversionService;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;

/**
 * MyBatis Plus 默认审计字段填充器。
 */
public class DefaultAuditMetaObjectHandler implements MetaObjectHandler {

    private final AuditContextProvider auditContextProvider;

    public DefaultAuditMetaObjectHandler(AuditContextProvider auditContextProvider) {
        this.auditContextProvider = auditContextProvider;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        AuditContext context = auditContextProvider.currentAuditContext();
        fillField(metaObject, "createBy", context.principal());
        fillField(metaObject, "updateBy", context.principal());
        fillField(metaObject, "createTime", context.timestamp());
        fillField(metaObject, "updateTime", context.timestamp());
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        AuditContext context = auditContextProvider.currentAuditContext();
        fillField(metaObject, "updateBy", context.principal());
        fillField(metaObject, "updateTime", context.timestamp());
    }

    private void fillField(MetaObject metaObject, String fieldName, Object rawValue) {
        if (!metaObject.hasSetter(fieldName)) {
            return;
        }
        Object current = getFieldValByName(fieldName, metaObject);
        if (current != null && ("createBy".equals(fieldName) || "createTime".equals(fieldName))) {
            return;
        }
        Object converted = convertValue(rawValue, metaObject.getSetterType(fieldName));
        setFieldValByName(fieldName, converted, metaObject);
    }

    private Object convertValue(Object rawValue, Class<?> targetType) {
        if (rawValue == null || targetType == null || targetType.isInstance(rawValue)) {
            return rawValue;
        }
        if (rawValue instanceof Instant instant) {
            if (LocalDateTime.class.equals(targetType)) {
                return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
            }
            if (Date.class.equals(targetType)) {
                return Date.from(instant);
            }
            if (Long.class.equals(targetType) || long.class.equals(targetType)) {
                return instant.toEpochMilli();
            }
            if (String.class.equals(targetType)) {
                return instant.toString();
            }
        }
        if (DefaultConversionService.getSharedInstance().canConvert(rawValue.getClass(), targetType)) {
            return DefaultConversionService.getSharedInstance().convert(rawValue, targetType);
        }
        return rawValue;
    }

}
