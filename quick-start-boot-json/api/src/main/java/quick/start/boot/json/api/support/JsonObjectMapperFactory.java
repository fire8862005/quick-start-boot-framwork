package quick.start.boot.json.api.support;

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
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.NumberSerializer;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;

import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

/**
 * 统一 ObjectMapper 构造工厂。
 * <p>
 * 这是面向外部模块公开的非 Spring 场景 JSON 入口，
 * 用于在不依赖 `json-core` 的前提下复用本模块约定的默认序列化行为。
 */
public final class JsonObjectMapperFactory {

    private static final long MAX_SAFE_INTEGER = 9007199254740991L;
    private static final long MIN_SAFE_INTEGER = -9007199254740991L;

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

        objectMapper.registerModule(buildSupportModule(effectiveSettings));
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
            objectMapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
            objectMapper.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        }

        new JsonSubtypeRegistrationService().register(objectMapper,
                subtypeRegistrars == null ? List.of() : subtypeRegistrars);
        return objectMapper;
    }

    private static JavaTimeModule buildJavaTimeModule(JsonMapperSettings settings) {
        JavaTimeModule javaTimeModule = new JavaTimeModule();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(settings.getLocalDateTimeFormat());
        javaTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        javaTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return javaTimeModule;
    }

    private static SimpleModule buildSupportModule(JsonMapperSettings settings) {
        SimpleModule module = new SimpleModule("quickStartJsonSupportModule");
        if (settings.isSafeNumberToString()) {
            BigNumberSerializer serializer = new BigNumberSerializer();
            module.addSerializer(Long.class, serializer);
            module.addSerializer(Long.TYPE, serializer);
            module.addSerializer(java.math.BigInteger.class, serializer);
            module.addSerializer(java.math.BigDecimal.class, ToStringSerializer.instance);
        }
        return module;
    }

    private static TimeZone resolveTimeZone(JsonMapperSettings settings) {
        if (settings.getTimeZone() == null || settings.getTimeZone().isBlank()) {
            return TimeZone.getDefault();
        }
        return TimeZone.getTimeZone(settings.getTimeZone());
    }

    /**
     * 用于保护超出 JavaScript 安全整数范围的数值输出。
     */
    private static final class BigNumberSerializer extends NumberSerializer {

        private BigNumberSerializer() {
            super(Number.class);
        }

        @Override
        public void serialize(Number value,
                              com.fasterxml.jackson.core.JsonGenerator gen,
                              com.fasterxml.jackson.databind.SerializerProvider provider)
                throws java.io.IOException {
            long longValue = value.longValue();
            if (longValue > MIN_SAFE_INTEGER && longValue < MAX_SAFE_INTEGER) {
                super.serialize(value, gen, provider);
                return;
            }
            gen.writeString(value.toString());
        }
    }
}
