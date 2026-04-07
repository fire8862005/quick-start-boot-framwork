package org.dw.ai.autoconfigure.tool;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

/**
 * 基于 Spring BeanFactory 解析工具候选项。
 * <p>
 * 这个类承担“扫描 Spring Bean 并发现 @AgentTool”的适配职责，避免 core 直接依赖容器扫描能力。
 */
public class SpringAgentToolCandidateResolver {

    /**
     * 从 Spring 容器中解析全部工具候选项。
     *
     * @param beanFactory Spring BeanFactory
     * @return 已发现的工具候选项
     */
    public List<AgentToolRegistry.ToolMethodCandidate> resolve(ListableBeanFactory beanFactory) {
        List<AgentToolRegistry.ToolMethodCandidate> candidates = new ArrayList<>();
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            Class<?> beanType = beanFactory.getType(beanName, false);
            if (beanType == null) {
                continue;
            }
            Class<?> userClass = resolveUserClass(beanFactory, beanName, beanType);
            selectToolMethods(userClass).forEach((method, annotation) -> candidates.add(
                    new AgentToolRegistry.ToolMethodCandidate(() -> beanFactory.getBean(beanName), method,
                            annotation, beanName)));
        }
        return candidates;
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

}
