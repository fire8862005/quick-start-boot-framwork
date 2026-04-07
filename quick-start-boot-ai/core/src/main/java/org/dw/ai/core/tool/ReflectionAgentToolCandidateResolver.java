package org.dw.ai.core.tool;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dw.ai.api.annotation.AgentTool;

/**
 * 基于普通反射解析工具候选项。
 * <p>
 * 这个解析器不依赖 Spring，只负责把一组现成对象里的 `@AgentTool` 方法提取成候选项。
 */
public class ReflectionAgentToolCandidateResolver {

    /**
     * 解析一组对象中的工具候选项。
     *
     * @param beans 工具宿主对象集合
     * @return 已发现的工具候选项
     */
    public List<AgentToolRegistry.ToolMethodCandidate> resolve(Collection<Object> beans) {
        List<AgentToolRegistry.ToolMethodCandidate> candidates = new ArrayList<>();
        for (Object bean : beans) {
            Class<?> beanType = resolvePrimaryType(bean.getClass());
            selectToolMethods(beanType).forEach((method, annotation) -> candidates.add(
                    new AgentToolRegistry.ToolMethodCandidate(() -> bean, method, annotation, beanType.getName())));
        }
        return candidates;
    }

    private Map<Method, AgentTool> selectToolMethods(Class<?> beanType) {
        Map<Method, AgentTool> selectedMethods = new LinkedHashMap<>();
        Set<String> seenSignatures = new LinkedHashSet<>();
        for (Class<?> candidateType : candidateTypes(beanType)) {
            for (Method method : candidateType.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                AgentTool annotation = method.getAnnotation(AgentTool.class);
                if (annotation == null) {
                    continue;
                }
                String signature = signature(method);
                if (seenSignatures.add(signature)) {
                    selectedMethods.put(method, annotation);
                }
            }
        }
        return selectedMethods;
    }

    private List<Class<?>> candidateTypes(Class<?> beanType) {
        Set<Class<?>> orderedTypes = new LinkedHashSet<>();
        collectClassHierarchy(beanType, orderedTypes);
        for (Class<?> interfaceType : beanType.getInterfaces()) {
            collectInterfaceHierarchy(interfaceType, orderedTypes);
        }
        return List.copyOf(orderedTypes);
    }

    private void collectClassHierarchy(Class<?> type, Set<Class<?>> orderedTypes) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            orderedTypes.add(current);
            for (Class<?> interfaceType : current.getInterfaces()) {
                collectInterfaceHierarchy(interfaceType, orderedTypes);
            }
            current = current.getSuperclass();
        }
    }

    private void collectInterfaceHierarchy(Class<?> type, Set<Class<?>> orderedTypes) {
        if (type == null || !orderedTypes.add(type)) {
            return;
        }
        for (Class<?> superInterface : type.getInterfaces()) {
            collectInterfaceHierarchy(superInterface, orderedTypes);
        }
    }

    private Class<?> resolvePrimaryType(Class<?> beanType) {
        if (Proxy.isProxyClass(beanType)) {
            Class<?>[] interfaces = beanType.getInterfaces();
            if (interfaces.length > 0) {
                return interfaces[0];
            }
            return beanType;
        }
        Class<?> current = beanType;
        while (current.getName().contains("$$")
                && current.getSuperclass() != null
                && current.getSuperclass() != Object.class) {
            current = current.getSuperclass();
        }
        return current;
    }

    private String signature(Method method) {
        StringBuilder builder = new StringBuilder(method.getName()).append('(');
        Class<?>[] parameterTypes = method.getParameterTypes();
        for (int i = 0; i < parameterTypes.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(parameterTypes[i].getName());
        }
        return builder.append(')').toString();
    }

}
