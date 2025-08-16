package org.dw.netty.common.config;

import java.text.SimpleDateFormat;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.NettyProperties;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty Jackson自动配置类
 * <p>
 * 负责配置Jackson ObjectMapper，提供全局统一的序列化/反序列化策略。
 * 提供通用配置项，不干涉特定类型的序列化行为。
 * <p>
 * 多态类型处理通过在Message接口上添加@JsonTypeInfo注解实现，
 * 此配置类只提供通用的ObjectMapper基础配置。
 *
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class NettyJacksonConfiguration {

    private final NettyProperties nettyProperties;
    private final Environment environment;

    /**
     * 创建全局默认的ObjectMapper，提供通用的序列化/反序列化行为
     */
    @Bean
    @Primary
    public ObjectMapper objectMapper(Jackson2ObjectMapperBuilder builder) {
        // 使用Builder模式构建ObjectMapper，便于配置
        NettyProperties.JacksonProperties jacksonProps = nettyProperties.getJackson();

        log.debug("[objectMapper] 配置Jackson ObjectMapper: 时间格式='{}'", 
                jacksonProps.getDateFormat());

        try {
            // 使用Builder模式构建JsonMapper
            // JsonMapper.Builder builder = JsonMapper.builder();

            // 注册Java 8日期时间模块
            builder.modules(new JavaTimeModule());

            // 配置基本特性
            configureMapperFeatures(builder, jacksonProps);

            // 配置序列化特性
            configureSerializationFeatures(builder, jacksonProps);

            // 配置反序列化特性
            configureDeserializationFeatures(builder, jacksonProps);
            
            // 配置日期格式
            configureDateFormat(builder, jacksonProps);
            
            // 配置可见性
            configureVisibility(builder, jacksonProps);
            
            // 配置特定环境设置
            applyProfileSpecificConfigurations(builder);
            
            // 构建最终的ObjectMapper
            ObjectMapper mapper = builder.build();

            log.info("[objectMapper] 配置通用ObjectMapper完成: 日期格式='{}', 序列化策略={}, 注解优先",
                    jacksonProps.getDateFormat(),
                    mapper.getSerializationConfig().getDefaultPropertyInclusion());

            return mapper;
        } catch (Exception e) {
            log.error("[objectMapper] 配置ObjectMapper失败", e);
            throw new BeanCreationException("Failed to configure ObjectMapper", e);
        }
    }

    /**
     * 应用特定环境的配置
     * 根据当前激活的环境（开发/测试/生产）应用不同配置
     */
    private void applyProfileSpecificConfigurations(Jackson2ObjectMapperBuilder builder) {
        if (environment.acceptsProfiles(profiles -> profiles.test("dev") || profiles.test("development"))) {
            // 开发环境配置
            builder.featuresToEnable(SerializationFeature.INDENT_OUTPUT);
            log.debug("检测到开发环境，启用JSON格式化输出");
        } else if (environment.acceptsProfiles(profiles -> profiles.test("prod") || profiles.test("production"))) {
            // 生产环境配置
            builder.featuresToDisable(SerializationFeature.INDENT_OUTPUT);
            log.debug("检测到生产环境，禁用JSON格式化输出，优化性能");
        }
    }

    /**
     * 配置基本特性
     */
    private void configureMapperFeatures(Jackson2ObjectMapperBuilder builder, NettyProperties.JacksonProperties props) {
        // 启用或禁用自动检测注解
        builder.featuresToEnable(MapperFeature.USE_ANNOTATIONS); // 始终启用注解

        // 忽略未知枚举值
        builder.featuresToEnable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS);

        // 设置JSON包含策略，默认包括非空字段
        JsonInclude.Include inclusionStrategy = JsonInclude.Include.NON_NULL;
        if (StringUtils.hasText(props.getSerializationInclusion())) {
            try {
                inclusionStrategy = JsonInclude.Include.valueOf(props.getSerializationInclusion().toUpperCase());
                log.debug("设置自定义序列化包含策略: {}", inclusionStrategy);
            } catch (IllegalArgumentException e) {
                log.warn("无效的序列化包含策略 '{}', 使用默认值: NON_NULL", props.getSerializationInclusion());
            }
        }
        builder.serializationInclusion(inclusionStrategy);

        // 其他高级特性配置
        if (props.isSortProperties()) {
            builder.featuresToEnable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
        } else {
            builder.featuresToDisable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
        }
    }

    /**
     * 配置序列化特性
     */
    private void configureSerializationFeatures(Jackson2ObjectMapperBuilder builder, NettyProperties.JacksonProperties props) {
        // 使用ISO-8601格式序列化日期，而非时间戳
        if (props.isWriteDatesAsTimestamps()) {
            builder.featuresToEnable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        } else {
            builder.featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        }

        // 允许序列化空对象
        builder.featuresToDisable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

        // 格式化输出（仅在开发环境有用，生产环境可以关闭以提高性能）
        if (props.isPrettyPrint()) {
            builder.featuresToEnable(SerializationFeature.INDENT_OUTPUT);
        } else {
            builder.featuresToDisable(SerializationFeature.INDENT_OUTPUT);
        }

        // 配置特殊字符转义 - 使用Jackson2ObjectMapperBuilder API而不是直接构建
        if (props.isEscapeNonAscii()) {
            builder.featuresToEnable(JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature());
        } else {
            builder.featuresToDisable(JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature());
        }

        log.debug("序列化特性配置: 日期时间戳={}, 格式化输出={}, 转义非ASCII={}",
                props.isWriteDatesAsTimestamps(),
                props.isPrettyPrint(),
                props.isEscapeNonAscii());
    }

    /**
     * 配置反序列化特性
     */
    private void configureDeserializationFeatures(Jackson2ObjectMapperBuilder builder, NettyProperties.JacksonProperties props) {
        // 忽略未知属性，提高向前兼容性
        if (props.isFailOnUnknownProperties()) {
            builder.featuresToEnable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        } else {
            builder.featuresToDisable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        }

        // 允许单值当作数组处理
        builder.featuresToEnable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);

        // 允许将空字符串解析为null对象
        if (props.isAcceptEmptyStringAsNull()) {
            builder.featuresToEnable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT);
        } else {
            builder.featuresToDisable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT);
        }

        // 枚举值的大小写敏感性
        if (props.isFailOnNumbersForEnums()) {
            builder.featuresToEnable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        } else {
            builder.featuresToDisable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS);
        }

        log.debug("反序列化特性配置: 忽略未知属性={}, 空字符串作null={}, 枚举数字失败={}",
                !props.isFailOnUnknownProperties(),
                props.isAcceptEmptyStringAsNull(),
                props.isFailOnNumbersForEnums());
    }

    /**
     * 配置日期格式
     */
    private void configureDateFormat(Jackson2ObjectMapperBuilder builder, NettyProperties.JacksonProperties props) {
        if (StringUtils.hasText(props.getDateFormat())) {
            try {
                SimpleDateFormat dateFormat = new SimpleDateFormat(props.getDateFormat());

                // 设置时区，优先使用配置，否则使用系统默认
                String timeZoneId = props.getTimeZone();
                if (StringUtils.hasText(timeZoneId)) {
                    dateFormat.setTimeZone(TimeZone.getTimeZone(timeZoneId));
                } else {
                    dateFormat.setTimeZone(TimeZone.getDefault());
                }

                builder.dateFormat(dateFormat);
                    
                log.debug("配置日期格式: {}, 时区: {}", props.getDateFormat(),
                        StringUtils.hasText(timeZoneId) ? timeZoneId : "系统默认");
            } catch (Exception e) {
                log.error("配置日期格式时出错: " + props.getDateFormat(), e);
            }
        }
    }

    /**
     * 配置字段可见性
     */
    private void configureVisibility(Jackson2ObjectMapperBuilder builder, NettyProperties.JacksonProperties props) {
        // 配置可见性，默认只关注字段（忽略getter/setter方法）
        if (props.isFieldVisibility()) {
            builder.visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
            builder.visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
            log.debug("配置字段可见性：字段优先");
        } else {
            // 保留默认可见性，使用getter/setter
            log.debug("使用默认可见性：方法优先");
        }
    }

    /**
     * 注册Message子类型处理，通过接口上的注解自动处理多态
     * <p>
     * 该定制器会扫描所有Message实现并将它们注册到Jackson，以支持多态反序列化：
     * 1. 优先使用@JsonTypeName注解指定的名称
     * 2. 如果没有注解，使用类名的小写形式作为逻辑名称
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer messageTypeCustomizer() {
        return builder -> builder.postConfigurer(mapper -> {
            if (!nettyProperties.getJackson().isEnableMessageSubtypeScan()) {
                log.debug("[messageTypeCustomizer] Message子类型扫描已禁用，跳过处理");
                return;
            }
            
            try {
                log.debug("[messageTypeCustomizer] 准备注册Message接口实现类到Jackson类型系统...");

                // 1.全局开启多态 +白名单配置
                // 在这里开启全局多态（影响所有 Object/抽象类型）
                // PolymorphicTypeValidator ptv = BasicPolymorphicTypeValidator.builder()
                //         .allowIfBaseType(Object.class) // 或更细粒度控制
                //         .allowIfSubType(YourSafeBasePackage.class) // 白名单
                //         .build();
                //
                // mapper.activateDefaultTyping(
                //         ptv,
                //         ObjectMapper.DefaultTyping.OBJECT_AND_NON_CONCRETE,
                //         JsonTypeInfo.As.PROPERTY
                // );

                // 2.精细化开启多态
                // 扫描并找出所有Message接口的实现类
                Set<Class<?>> messageSubtypes = findAllTargetClassSubtypes(Message.class);

                if (!messageSubtypes.isEmpty()) {
                    log.info("[messageTypeCustomizer] 成功发现Message子类型: 找到{}个实现类", messageSubtypes.size());

                    // 创建一个模块来注册所有子类型
                    SimpleModule module = new SimpleModule("MessageTypesModule");
                    
                    // 将每个子类型转换为NamedType并注册
                    NamedType[] namedTypes = messageSubtypes.stream()
                        .map(cls -> {
                            // 优先使用@JsonTypeName注解
                            JsonTypeName typeName = cls.getAnnotation(JsonTypeName.class);
                            String name;
                            
                            if (typeName != null) {
                                name = typeName.value();
                                log.debug("[messageTypeCustomizer] 注册Message子类: {} 使用@JsonTypeName名称: '{}'", 
                                        cls.getName(), name);
                            } else {
                                // 默认使用类名的小写形式
                                name = cls.getSimpleName().toLowerCase();
                                log.debug("[messageTypeCustomizer] 注册Message子类: {} 使用默认名称: '{}'", 
                                        cls.getName(), name);
                            }
                            
                            return new NamedType(cls, name);
                        })
                        .toArray(NamedType[]::new);
                    
                    // 注册所有子类型
                    module.registerSubtypes(namedTypes);
                    
                    // 将模块添加到ObjectMapper
                    mapper.registerModule(module);
                    
                    log.info("[messageTypeCustomizer] 已注册所有Message子类型到Jackson类型解析器");
                } else {
                    log.warn("[messageTypeCustomizer] 未找到Message接口的实现类，请检查扫描路径配置");
                }
            } catch (ClassNotFoundException e) {
                log.error("[messageTypeCustomizer] 扫描Message子类时出错", e);
                throw new BeanCreationException("Failed to scan Message subtypes", e);
            }
        });
    }

    /**
     * 查找所有Message接口的实现类
     */
    private Set<Class<?>> findAllTargetClassSubtypes(Class<?> targetType) throws ClassNotFoundException {
        Set<Class<?>> subtypes = new HashSet<>();
        ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new AssignableTypeFilter(targetType));

        // 扫描框架包
        Set<BeanDefinition> components = provider.findCandidateComponents("org.dw.netty");
        log.debug("[findAllMessageSubtypes] 在org.dw.netty包中找到{}个Message实现类候选", components.size());

        // 如果有应用程序包路径配置，也扫描应用程序包
        if (StringUtils.hasText(nettyProperties.getMessageScanBasePackage())) {
            String basePackage = nettyProperties.getMessageScanBasePackage();
            Set<BeanDefinition> userComponents = provider.findCandidateComponents(basePackage);
            components.addAll(userComponents);
            log.debug("[findAllMessageSubtypes] 在用户配置包{}中找到{}个Message实现类候选", basePackage, userComponents.size());
        }

        // 处理所有找到的组件
        for (BeanDefinition component : components) {
            String className = component.getBeanClassName();
            if (className != null) {
                Class<?> cls = ClassUtils.forName(className, ClassUtils.getDefaultClassLoader());
                subtypes.add(cls);
            }
        }

        return subtypes;
    }
} 