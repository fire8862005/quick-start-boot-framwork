package org.dw.ai.core.tool;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.Validator;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import quick.start.boot.json.api.JsonOperations;

/**
 * 工具注册表，负责扫描工具方法并执行调用。
 */
public class AgentToolRegistry {

    private final Map<String, RegisteredAgentTool> toolsByName;

    public AgentToolRegistry(Collection<Object> beans, JsonOperations jsonOperations, Validator validator) {
        Map<String, RegisteredAgentTool> mappings = new LinkedHashMap<>();
        for (Object bean : beans) {
            registerBean(bean, mappings, jsonOperations, validator);
        }
        this.toolsByName = Map.copyOf(mappings);
    }

    public AgentToolRegistry(ListableBeanFactory beanFactory, JsonOperations jsonOperations, Validator validator) {
        Map<String, RegisteredAgentTool> mappings = new LinkedHashMap<>();
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            registerBean(beanFactory, beanName, mappings, jsonOperations, validator);
        }
        this.toolsByName = Map.copyOf(mappings);
    }

    public Collection<AgentToolDescriptor> descriptors() {
        return this.toolsByName.values()
                .stream()
                .map(RegisteredAgentTool::descriptor)
                .toList();
    }

    public boolean isEmpty() {
        return this.toolsByName.isEmpty();
    }

    public AgentToolDescriptor getDescriptor(String toolName) {
        RegisteredAgentTool tool = this.toolsByName.get(toolName);
        return tool == null ? null : tool.descriptor();
    }

    public AgentToolCallResult execute(AgentToolCallRequest request, AgentToolExecutionContext context) {
        RegisteredAgentTool tool = this.toolsByName.get(request.toolName());
        if (tool == null) {
            return new AgentToolCallResult(request.id(), request.toolName(), null, false, "未找到工具: " + request.toolName());
        }
        return tool.execute(request, context);
    }

    private void registerBean(Object bean,
                              Map<String, RegisteredAgentTool> mappings,
                              JsonOperations jsonOperations,
                              Validator validator) {
        Class<?> beanType = ClassUtils.getUserClass(bean.getClass());
        selectToolMethods(beanType).forEach((method, annotation) -> {
            RegisteredAgentTool registeredTool = RegisteredAgentTool.create(bean, method, annotation, jsonOperations, validator);
            registerMapping(mappings, registeredTool, beanType.getName(), method);
        });
    }

    private void registerBean(ListableBeanFactory beanFactory,
                              String beanName,
                              Map<String, RegisteredAgentTool> mappings,
                              JsonOperations jsonOperations,
                              Validator validator) {
        Class<?> beanType = beanFactory.getType(beanName, false);
        if (beanType == null) {
            return;
        }
        Class<?> userClass = resolveUserClass(beanFactory, beanName, beanType);
        selectToolMethods(userClass).forEach((method, annotation) -> {
            RegisteredAgentTool registeredTool = RegisteredAgentTool.create(
                    () -> beanFactory.getBean(beanName), method, annotation, jsonOperations, validator);
            registerMapping(mappings, registeredTool, beanName, method);
        });
    }

    private Map<Method, AgentTool> selectToolMethods(Class<?> beanType) {
        return MethodIntrospector.selectMethods(beanType,
                (Method method) -> AnnotatedElementUtils.findMergedAnnotation(method, AgentTool.class));
    }

    private Class<?> resolveUserClass(ListableBeanFactory beanFactory, String beanName, Class<?> beanType) {
        Class<?> userClass = ClassUtils.getUserClass(beanType);
        if (!userClass.isInterface()) {
            return userClass;
        }
        if (beanFactory instanceof ConfigurableListableBeanFactory configurableListableBeanFactory
                && configurableListableBeanFactory.containsBeanDefinition(beanName)) {
            BeanDefinition beanDefinition = configurableListableBeanFactory.getBeanDefinition(beanName);
            String beanClassName = beanDefinition.getBeanClassName();
            if (beanClassName != null && !beanClassName.isBlank()) {
                try {
                    return ClassUtils.forName(beanClassName, configurableListableBeanFactory.getBeanClassLoader());
                }
                catch (ClassNotFoundException ex) {
                    return userClass;
                }
            }
        }
        return userClass;
    }

    private void registerMapping(Map<String, RegisteredAgentTool> mappings,
                                 RegisteredAgentTool registeredTool,
                                 String source,
                                 Method method) {
        String toolName = registeredTool.descriptor().name();
        RegisteredAgentTool previous = mappings.putIfAbsent(toolName, registeredTool);
        if (previous != null) {
            throw new IllegalStateException("检测到重复工具名: " + toolName + "，来源=" + source + "#" + method.getName());
        }
    }

}
