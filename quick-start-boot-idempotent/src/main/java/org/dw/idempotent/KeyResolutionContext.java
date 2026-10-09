package org.dw.idempotent;

import java.lang.reflect.Method;
import org.springframework.util.Assert;

/** 同步调用上下文；参数数组采用防御性复制。 */
public record KeyResolutionContext(Object target, Method method, Object[] arguments) {

    public KeyResolutionContext {
        Assert.notNull(target, "target must not be null");
        Assert.notNull(method, "method must not be null");
        Assert.notNull(arguments, "arguments must not be null");
        arguments = arguments.clone();
    }

    @Override
    public Object[] arguments() {
        return arguments.clone();
    }

}
