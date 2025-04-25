package quick.start.boot.common.orm.core.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import quick.start.boot.common.orm.core.enums.OrmType;


@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OrmStrategy {
    OrmType value() default OrmType.JPA;
}
