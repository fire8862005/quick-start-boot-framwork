package quick.start.boot.json.core.support;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.TimeZone;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;

import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

/**
 * 统一 ObjectMapper 构造工厂。
 * <p>
 * 用于在非 Spring 场景下复用与自动装配默认值一致的 JSON 行为。
 */
public final class JsonObjectMapperFactory {

    private JsonObjectMapperFactory() {
    }

    /**
     * 使用默认设置创建 ObjectMapper。
     *
     * @return 默认 ObjectMapper
     */
    public static ObjectMapper createDefaultMapper() {
        return createMapper(new JsonMapperSettings(), List.of());
    }

    /**
     * 使用指定设置和多态注册器创建 ObjectMapper。
     *
     * @param settings 统一设置
     * @param subtypeRegistrars 多态注册器
     * @return 创建好的 ObjectMapper
     */
    public static ObjectMapper createMapper(JsonMapperSettings settings,
                                            Collection<JsonSubtypeRegistrar> subtypeRegistrars) {
        JsonMapperSettings effectiveSettings = settings == null ? new JsonMapperSettings() : settings;
        ObjectMapper objectMapper = new ObjectMapper();

        // 先注册基础模块，再统一设置 feature，顺序上更贴近 Spring Boot 自动装配时的构建过程。
        objectMapper.registerModule(new DefaultJsonSupportModule(effectiveSettings.isSafeNumberToString()));
        objectMapper.registerModule(buildJavaTimeModule(effectiveSettings));
        objectMapper.setSerializationInclusion(effectiveSettings.getSerializationInclusion());
        objectMapper.setTimeZone(resolveTimeZone(effectiveSettings));
        if (effectiveSettings.getDateFormat() != null && !effectiveSettings.getDateFormat().isBlank()) {
            SimpleDateFormat dateFormat = new SimpleDateFormat(effectiveSettings.getDateFormat());
            dateFormat.setTimeZone(resolveTimeZone(effectiveSettings));
            objectMapper.setDateFormat(dateFormat);
        }

        objectMapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS,
                effectiveSettings.isWriteDatesAsTimestamps());
        objectMapper.configure(SerializationFeature.INDENT_OUTPUT, effectiveSettings.isPrettyPrint());
        objectMapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                effectiveSettings.isFailOnUnknownProperties());
        objectMapper.configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT,
                effectiveSettings.isAcceptEmptyStringAsNull());
        objectMapper.configure(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS,
                effectiveSettings.isFailOnNumbersForEnums());
        objectMapper.configure(MapperFeature.USE_ANNOTATIONS, true);
        objectMapper.configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY,
                effectiveSettings.isSortProperties());
        objectMapper.getFactory().configure(JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature(),
                effectiveSettings.isEscapeNonAscii());

        if (effectiveSettings.isFieldVisibility()) {
            // 开启后表示显式切换到字段序列化模式，不再依赖 getter/setter。
            objectMapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
            objectMapper.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        }

        // 多态注册放在最后，避免注册器拿到的 ObjectMapper 还是“半成品”。
        new JsonSubtypeRegistrationService().register(objectMapper,
                subtypeRegistrars == null ? List.of() : subtypeRegistrars);
        return objectMapper;
    }

    private static JavaTimeModule buildJavaTimeModule(JsonMapperSettings settings) {
        JavaTimeModule javaTimeModule = new JavaTimeModule();
        // LocalDateTime 单独走 JavaTimeModule，避免和传统 Date 的格式配置互相覆盖。
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(settings.getLocalDateTimeFormat());
        javaTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        javaTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return javaTimeModule;
    }

    private static TimeZone resolveTimeZone(JsonMapperSettings settings) {
        if (settings.getTimeZone() == null || settings.getTimeZone().isBlank()) {
            return TimeZone.getDefault();
        }
        return TimeZone.getTimeZone(settings.getTimeZone());
    }
}
