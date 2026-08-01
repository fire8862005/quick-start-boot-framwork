package quick.start.boot.json.autoconfigure;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.TimeZone;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.api.support.JsonSubtypeRegistrationService;
import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;
import quick.start.boot.json.core.support.DefaultJsonOperations;
import quick.start.boot.json.core.support.DefaultJsonSupportModule;

/**
 * JSON 模块自动配置。
 * <p>
 * 这里的目标不是“再造一套 Jackson 自动配置”，而是在 Spring Boot 默认 Jackson 装配前，
 * 把本模块约定的时间格式、大整数保护、可见性策略和多态扩展点统一收拢进去， 让业务方直接注入 {@link JsonOperations} 或
 * {@link ObjectMapper} 时拿到的就是同一套规则。
 */
@AutoConfiguration(before = JacksonAutoConfiguration.class)
@EnableConfigurationProperties(JsonModuleProperties.class)
public class JsonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public JsonSubtypeRegistrationService jsonSubtypeRegistrationService() {
        return new JsonSubtypeRegistrationService();
    }

    @Bean
    @ConditionalOnMissingBean(name = "quickStartJsonSupportModule")
    public Module quickStartJsonSupportModule(JsonModuleProperties properties) {
        // 这里承载与业务无关的通用规则，例如大整数安全序列化。
        return new DefaultJsonSupportModule(properties.isSafeNumberToString());
    }

    @Bean
    @ConditionalOnMissingBean(name = "quickStartJsonJavaTimeModule")
    public Module quickStartJsonJavaTimeModule(JsonModuleProperties properties) {
        JavaTimeModule javaTimeModule = new JavaTimeModule();
        // LocalDateTime 的格式必须和 properties 中的配置保持一致，
        // 否则 Date 与 Java Time 类型会出现“同模块不同格式”的割裂行为。
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(properties.getLocalDateTimeFormat());
        javaTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        javaTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
        return javaTimeModule;
    }

    @Bean
    @ConditionalOnMissingBean(name = "quickStartJsonBuilderCustomizer")
    public Jackson2ObjectMapperBuilderCustomizer quickStartJsonBuilderCustomizer(JsonModuleProperties properties) {
        return builder -> {
            // 统一 inclusion 和时区，保证 Spring MVC、消息转换器、JsonOperations
            // 以及直接注入 ObjectMapper 时都共用同一套基础行为。
            builder.serializationInclusion(properties.getSerializationInclusion());
            builder.timeZone(resolveTimeZone(properties));

            if (properties.getDateFormat() != null && !properties.getDateFormat().isBlank()) {
                SimpleDateFormat dateFormat = new SimpleDateFormat(properties.getDateFormat());
                dateFormat.setTimeZone(resolveTimeZone(properties));
                builder.dateFormat(dateFormat);
            }

            configureSerialization(builder, properties);
            configureDeserialization(builder, properties);
            configureMapper(builder, properties);
            configureVisibility(builder, properties);
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "quickStartJsonSubtypeCustomizer")
    public Jackson2ObjectMapperBuilderCustomizer quickStartJsonSubtypeCustomizer(
            ObjectProvider<JsonSubtypeRegistrar> registrars, JsonSubtypeRegistrationService registrationService) {
        return builder -> builder.postConfigurer(mapper -> {
            // 多态注册放在 postConfigurer 阶段，
            // 是为了等 builder 已经把模块和基础特性都装到 ObjectMapper 上之后再统一追加扩展类型。
            List<JsonSubtypeRegistrar> registrarList = registrars.orderedStream().toList();
            registrationService.register(mapper, registrarList);
        });
    }

    @Bean
    @ConditionalOnMissingBean
    public JsonOperations jsonOperations(ObjectMapper objectMapper) {
        return new DefaultJsonOperations(objectMapper);
    }

    private void configureSerialization(Jackson2ObjectMapperBuilder builder, JsonModuleProperties properties) {
        // 这些序列化开关会直接影响对外 JSON 表达，单独抽成方法便于和非 Spring 工厂保持一致。
        if (properties.isWriteDatesAsTimestamps()) {
            builder.featuresToEnable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        }
        else {
            builder.featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        }

        if (properties.isPrettyPrint()) {
            builder.featuresToEnable(SerializationFeature.INDENT_OUTPUT);
        }
        else {
            builder.featuresToDisable(SerializationFeature.INDENT_OUTPUT);
        }

        if (properties.isEscapeNonAscii()) {
            builder.featuresToEnable(JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature());
        }
        else {
            builder.featuresToDisable(JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature());
        }

        builder.featuresToDisable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    }

    private void configureDeserialization(Jackson2ObjectMapperBuilder builder, JsonModuleProperties properties) {
        // 反序列化容错与严格度统一收口，避免不同入口各自配置造成行为漂移。
        if (properties.isFailOnUnknownProperties()) {
            builder.featuresToEnable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        }
        else {
            builder.featuresToDisable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        }

        if (properties.isAcceptEmptyStringAsNull()) {
            builder.featuresToEnable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT);
        }
        else {
            builder.featuresToDisable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT);
        }

        if (properties.isFailOnNumbersForEnums()) {
            builder.featuresToEnable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        }
        else {
            builder.featuresToDisable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        }
    }

    private void configureMapper(Jackson2ObjectMapperBuilder builder, JsonModuleProperties properties) {
        builder.featuresToEnable(MapperFeature.USE_ANNOTATIONS);
        if (properties.isSortProperties()) {
            builder.featuresToEnable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
        }
        else {
            builder.featuresToDisable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
        }
    }

    private void configureVisibility(Jackson2ObjectMapperBuilder builder, JsonModuleProperties properties) {
        if (!properties.isFieldVisibility()) {
            return;
        }
        // 开启 field-visibility 后，会切换为“只看字段、不看 getter/setter”的模式，
        // 适合没有公开访问器的内部 DTO，但也会改变 Jackson 默认的属性发现策略。
        builder.visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
        builder.visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
    }

    private TimeZone resolveTimeZone(JsonModuleProperties properties) {
        if (properties.getTimeZone() == null || properties.getTimeZone().isBlank()) {
            return TimeZone.getDefault();
        }
        return TimeZone.getTimeZone(properties.getTimeZone());
    }

}
