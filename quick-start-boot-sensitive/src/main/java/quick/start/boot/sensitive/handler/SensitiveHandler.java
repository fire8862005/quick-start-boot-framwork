package quick.start.boot.sensitive.handler;

import java.io.IOException;
import java.util.Objects;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;

import org.springframework.beans.BeansException;
import org.springframework.util.ObjectUtils;

import cn.hutool.extra.spring.SpringUtil;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.sensitive.annotation.Sensitive;
import quick.start.boot.sensitive.core.SensitiveService;
import quick.start.boot.sensitive.core.SensitiveStrategy;
import quick.start.boot.sensitive.support.SensitiveStrategyManager;

/**
 * 数据脱敏json序列化工具
 *
 * @author Yjoioooo
 */
@Slf4j
public class SensitiveHandler extends JsonSerializer<String> implements ContextualSerializer {


    private String strategyName;

    private String[] roleKey;

    private String[] perms;

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        try {
            SensitiveService sensitiveService = SpringUtil.getBean(SensitiveService.class);
            SensitiveStrategyManager sensitiveStrategyManager = SpringUtil.getBean(SensitiveStrategyManager.class);
            if (!ObjectUtils.isEmpty(sensitiveService) && !ObjectUtils.isEmpty(sensitiveStrategyManager)
                    && sensitiveService.isSensitive(roleKey, perms)) {
                // 动态获取脱敏策略
                SensitiveStrategy sensitiveStrategy = sensitiveStrategyManager.createSensitiveStrategy(strategyName);
                gen.writeString(sensitiveStrategy.desensitize(value));
            } else {
                gen.writeString(value);
            }
        } catch (BeansException e) {
            log.error("脱敏实现不存在, 采用默认处理 => {}", e.getMessage());
            gen.writeString(value);
        }
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property) throws JsonMappingException {
        Sensitive annotation = property.getAnnotation(Sensitive.class);
        if (Objects.nonNull(annotation) && Objects.equals(String.class, property.getType().getRawClass())) {
            this.strategyName = annotation.strategy();
            this.roleKey = annotation.roleKey();
            this.perms = annotation.perms();
            return this;
        }
        return prov.findValueSerializer(property.getType(), property);
    }

}
