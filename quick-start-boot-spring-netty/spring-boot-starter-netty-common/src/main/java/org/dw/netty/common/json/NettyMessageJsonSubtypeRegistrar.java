package org.dw.netty.common.json;

import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.databind.jsontype.NamedType;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.NettyProperties;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import quick.start.boot.json.api.exception.JsonSubtypeRegistrationException;
import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

/**
 * Netty {@link Message} 多态子类型注册器。
 */
public class NettyMessageJsonSubtypeRegistrar implements JsonSubtypeRegistrar {

    private final NettyProperties nettyProperties;

    public NettyMessageJsonSubtypeRegistrar(NettyProperties nettyProperties) {
        this.nettyProperties = nettyProperties;
    }

    @Override
    public Collection<NamedType> getNamedTypes() {
        if (!nettyProperties.getJackson().isEnableMessageSubtypeScan()) {
            return java.util.List.of();
        }

        try {
            Set<NamedType> namedTypes = new LinkedHashSet<>();
            for (Class<?> subtype : findAllMessageSubtypes()) {
                // 每个 Message 子类都映射成一个稳定 typeName，供 JSON 协议反序列化时定位具体实现类。
                namedTypes.add(new NamedType(subtype, resolveTypeName(subtype)));
            }
            return namedTypes;
        } catch (ClassNotFoundException exception) {
            throw new JsonSubtypeRegistrationException("扫描 Netty Message 子类型失败", exception);
        }
    }

    private Set<Class<?>> findAllMessageSubtypes() throws ClassNotFoundException {
        Set<Class<?>> subtypes = new LinkedHashSet<>();
        ClassPathScanningCandidateComponentProvider provider =
                new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new AssignableTypeFilter(Message.class));

        // 先扫框架内置消息，再按需补扫业务自定义包。
        collect(provider, "org.dw.netty", subtypes);
        if (StringUtils.hasText(nettyProperties.getMessageScanBasePackage())) {
            collect(provider, nettyProperties.getMessageScanBasePackage(), subtypes);
        }
        return subtypes;
    }

    private void collect(ClassPathScanningCandidateComponentProvider provider,
                         String basePackage,
                         Set<Class<?>> subtypes) throws ClassNotFoundException {
        Set<BeanDefinition> candidates = provider.findCandidateComponents(basePackage);
        for (BeanDefinition candidate : candidates) {
            String className = candidate.getBeanClassName();
            if (!StringUtils.hasText(className)) {
                continue;
            }
            Class<?> candidateType = ClassUtils.forName(className, ClassUtils.getDefaultClassLoader());
            if (!Message.class.isAssignableFrom(candidateType) || candidateType.isInterface()
                    || Modifier.isAbstract(candidateType.getModifiers())) {
                continue;
            }
            subtypes.add(candidateType);
        }
    }

    private String resolveTypeName(Class<?> subtype) {
        JsonTypeName typeName = subtype.getAnnotation(JsonTypeName.class);
        if (typeName != null && StringUtils.hasText(typeName.value())) {
            return typeName.value();
        }
        // 没显式标注时退化为简单类名小写，尽量保证默认规则可预测。
        return subtype.getSimpleName().toLowerCase();
    }
}
