package org.dw.ai.core.tool;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.model.AgentToolExecutionContext;
import quick.start.boot.json.api.JsonOperations;

/**
 * 工具 schema 与参数绑定辅助类。
 */
final class ToolSchemaSupport {

    private ToolSchemaSupport() {
    }

    static String buildInputSchema(Method method, JsonOperations jsonOperations) {
        ObjectMapper mapper = jsonOperations.rawMapper();
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();

        List<Parameter> businessParameters = businessParameters(method);
        if (businessParameters.size() == 1 && isComplexPojo(businessParameters.get(0).getType())) {
            appendPojoProperties(properties, required, businessParameters.get(0).getType());
        }
        else {
            for (Parameter parameter : businessParameters) {
                properties.put(parameter.getName(), toParameterSchema(parameter, parameter.getType()));
                if (isRequired(parameter)) {
                    required.add(parameter.getName());
                }
            }
        }

        schema.put("properties", properties);
        schema.put("required", required);
        try {
            return mapper.writeValueAsString(schema);
        }
        catch (Exception ex) {
            throw new IllegalStateException("生成工具输入 schema 失败", ex);
        }
    }

    static Object[] resolveInvocationArguments(Method method, String argumentsJson, AgentToolExecutionContext context,
                                               JsonOperations jsonOperations) {
        Parameter[] parameters = method.getParameters();
        Object[] resolved = new Object[parameters.length];
        JsonNode rootNode = argumentsJson == null || argumentsJson.isBlank()
                ? jsonOperations.rawMapper().createObjectNode()
                : jsonOperations.readTree(argumentsJson);
        List<Parameter> businessParameters = businessParameters(method);
        boolean singlePojo = businessParameters.size() == 1 && isComplexPojo(businessParameters.get(0).getType());
        for (int i = 0; i < parameters.length; i++) {
            Parameter parameter = parameters[i];
            if (AgentToolExecutionContext.class.isAssignableFrom(parameter.getType())) {
                resolved[i] = context;
                continue;
            }
            if (singlePojo) {
                resolved[i] = jsonOperations.rawMapper().convertValue(rootNode, parameter.getType());
                continue;
            }
            JsonNode valueNode = rootNode == null ? null : rootNode.get(parameter.getName());
            if (valueNode == null && rootNode != null && !rootNode.isObject()) {
                resolved[i] = jsonOperations.rawMapper().convertValue(rootNode, parameter.getType());
                continue;
            }
            resolved[i] = valueNode == null || valueNode.isNull()
                    ? null
                    : jsonOperations.rawMapper().convertValue(valueNode, jsonOperations.rawMapper().constructType((Type) parameter.getParameterizedType()));
        }
        return resolved;
    }

    private static List<Parameter> businessParameters(Method method) {
        List<Parameter> result = new ArrayList<>();
        for (Parameter parameter : method.getParameters()) {
            if (!AgentToolExecutionContext.class.isAssignableFrom(parameter.getType())) {
                result.add(parameter);
            }
        }
        return result;
    }

    private static Map<String, Object> toParameterSchema(Parameter parameter, Class<?> type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", schemaType(type));
        AgentToolParam annotation = parameter.getAnnotation(AgentToolParam.class);
        if (annotation != null) {
            schema.put("description", annotation.description());
        }
        return schema;
    }

    private static boolean isRequired(Parameter parameter) {
        AgentToolParam annotation = parameter.getAnnotation(AgentToolParam.class);
        if (annotation != null) {
            return annotation.required();
        }
        return !Optional.class.isAssignableFrom(parameter.getType());
    }

    private static void appendPojoProperties(Map<String, Object> properties, List<String> required, Class<?> type) {
        if (type.isRecord()) {
            for (RecordComponent component : type.getRecordComponents()) {
                Map<String, Object> schema = new LinkedHashMap<>();
                schema.put("type", schemaType(component.getType()));
                AgentToolParam annotation = component.getAnnotation(AgentToolParam.class);
                if (annotation != null) {
                    schema.put("description", annotation.description());
                }
                if (isRequired(component.getType(), annotation == null ? null : annotation.required())) {
                    required.add(component.getName());
                }
                properties.put(component.getName(), schema);
            }
            return;
        }
        for (Field field : type.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                continue;
            }
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", schemaType(field.getType()));
            AgentToolParam annotation = field.getAnnotation(AgentToolParam.class);
            if (annotation != null) {
                schema.put("description", annotation.description());
            }
            if (isRequired(field.getType(), annotation == null ? null : annotation.required())) {
                required.add(field.getName());
            }
            properties.put(field.getName(), schema);
        }
    }

    private static boolean isRequired(Class<?> type, Boolean explicitRequired) {
        if (explicitRequired != null) {
            return explicitRequired;
        }
        return !Optional.class.isAssignableFrom(type);
    }

    private static String schemaType(Class<?> type) {
        if (type == boolean.class || type == Boolean.class) {
            return "boolean";
        }
        if (type == int.class || type == long.class || type == short.class || type == Integer.class || type == Long.class
                || type == Short.class) {
            return "integer";
        }
        if (type == double.class || type == float.class || type == Double.class || type == Float.class) {
            return "number";
        }
        if (type.isArray() || java.util.Collection.class.isAssignableFrom(type)) {
            return "array";
        }
        if (type.isEnum() || CharSequence.class.isAssignableFrom(type) || type == java.time.LocalDateTime.class
                || type == java.time.OffsetDateTime.class) {
            return "string";
        }
        return "object";
    }

    private static boolean isComplexPojo(Class<?> type) {
        return !(type.isPrimitive()
                || Number.class.isAssignableFrom(type)
                || CharSequence.class.isAssignableFrom(type)
                || Boolean.class.isAssignableFrom(type)
                || type.isEnum()
                || java.util.Collection.class.isAssignableFrom(type)
                || java.util.Map.class.isAssignableFrom(type)
                || AgentToolExecutionContext.class.isAssignableFrom(type));
    }

}
