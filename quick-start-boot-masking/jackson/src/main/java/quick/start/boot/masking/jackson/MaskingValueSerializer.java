package quick.start.boot.masking.jackson;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingEngine;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingRequest;
import quick.start.boot.masking.api.MaskingStrategy;

/**
 * 保存单个属性的不可变掩码配置，避免序列化器复用造成状态串扰。
 */
final class MaskingValueSerializer extends JsonSerializer<Object> {

    private final MaskingEngine maskingEngine;
    private final String propertyName;
    private final Class<? extends MaskingStrategy> strategyType;
    private final Class<? extends MaskingPolicy> policyType;

    MaskingValueSerializer(MaskingEngine maskingEngine, String propertyName,
            Class<? extends MaskingStrategy> strategyType, Class<? extends MaskingPolicy> policyType) {
        this.maskingEngine = maskingEngine;
        this.propertyName = propertyName;
        this.strategyType = strategyType;
        this.policyType = policyType;
    }

    @Override
    public void serialize(Object value, JsonGenerator generator, SerializerProvider serializers) throws IOException {
        String source = (String) value;
        MaskingContext context = new MaskingContext(
                generator.currentValue(), propertyName, source, strategyType);
        String result = maskingEngine.mask(new MaskingRequest(context, policyType));
        if (result == null) {
            generator.writeNull();
            return;
        }
        generator.writeString(result);
    }
}
