package quick.start.boot.masking.jackson;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;

import quick.start.boot.masking.api.MaskingEngine;
import quick.start.boot.masking.api.exception.MaskingConfigurationException;
import quick.start.boot.masking.jackson.annotation.Mask;

/**
 * 将数据掩码注解接入杰克逊属性序列化流程。
 */
public final class MaskingJacksonModule extends SimpleModule {

    public MaskingJacksonModule(MaskingEngine maskingEngine) {
        super("quick-start-boot-masking");
        Objects.requireNonNull(maskingEngine, "数据掩码引擎不能为空");
        setSerializerModifier(new MaskingSerializerModifier(maskingEngine));
    }

    private static final class MaskingSerializerModifier extends BeanSerializerModifier {

        private final MaskingEngine maskingEngine;

        private MaskingSerializerModifier(MaskingEngine maskingEngine) {
            this.maskingEngine = maskingEngine;
        }

        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription beanDesc,
                List<BeanPropertyWriter> beanProperties) {
            for (BeanPropertyWriter property : beanProperties) {
                Mask annotation = property.getAnnotation(Mask.class);
                if (annotation == null) {
                    continue;
                }
                if (!String.class.equals(property.getType().getRawClass())) {
                    throw new MaskingConfigurationException(
                            "数据掩码注解只能用于字符串属性，属性：" + beanDesc.getBeanClass().getName() + "." + property.getName());
                }
                JsonSerializer<Object> serializer = new MaskingValueSerializer(maskingEngine, property.getName(),
                        annotation.strategy(), annotation.policy());
                property.assignSerializer(serializer);
            }
            return beanProperties;
        }

    }

}
