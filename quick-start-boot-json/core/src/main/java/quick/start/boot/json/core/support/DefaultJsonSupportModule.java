package quick.start.boot.json.core.support;

import java.math.BigDecimal;
import java.math.BigInteger;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import quick.start.boot.json.core.handler.BigNumberSerializer;

/**
 * JSON 模块默认扩展。
 * <p>
 * 该模块只承载与业务无关的通用序列化规则。
 */
public class DefaultJsonSupportModule extends SimpleModule {

    public DefaultJsonSupportModule(boolean safeNumberToString) {
        super("quickStartJsonSupportModule");
        if (safeNumberToString) {
            // Long / BigInteger 最容易在前端丢精度，因此统一转交给安全序列化器。
            addSerializer(Long.class, BigNumberSerializer.INSTANCE);
            addSerializer(Long.TYPE, BigNumberSerializer.INSTANCE);
            addSerializer(BigInteger.class, BigNumberSerializer.INSTANCE);
            // BigDecimal 保留字符串表达，避免科学计数法或精度被前端误处理。
            addSerializer(BigDecimal.class, ToStringSerializer.instance);
        }
    }

}
