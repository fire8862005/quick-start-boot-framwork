package quick.start.boot.json.core.handler;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JacksonStdImpl;
import com.fasterxml.jackson.databind.ser.std.NumberSerializer;

/**
 * 处理超出 JavaScript 安全整数范围的数值序列化。
 */
@JacksonStdImpl
public class BigNumberSerializer extends NumberSerializer {

    /**
     * 共享实例。
     */
    public static final BigNumberSerializer INSTANCE = new BigNumberSerializer(Number.class);

    private static final long MAX_SAFE_INTEGER = 9007199254740991L;

    private static final long MIN_SAFE_INTEGER = -9007199254740991L;

    public BigNumberSerializer(Class<? extends Number> rawType) {
        super(rawType);
    }

    @Override
    public void serialize(Number value, JsonGenerator gen, SerializerProvider provider) throws IOException {
        // 当前实现采用“保守策略”：
        // 只要数值接近或超出 JavaScript 安全整数边界，就统一转字符串，优先避免前端精度风险。
        if (value.longValue() > MIN_SAFE_INTEGER && value.longValue() < MAX_SAFE_INTEGER) {
            super.serialize(value, gen, provider);
            return;
        }
        gen.writeString(value.toString());
    }

}
