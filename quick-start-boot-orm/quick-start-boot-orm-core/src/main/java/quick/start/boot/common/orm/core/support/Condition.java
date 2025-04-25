package quick.start.boot.common.orm.core.support;

public interface Condition {

    String field();

    Conditions buildConditons();

    Object value();
}
