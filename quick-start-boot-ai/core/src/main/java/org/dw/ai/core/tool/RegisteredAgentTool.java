package org.dw.ai.core.tool;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.function.Supplier;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.executable.ExecutableValidator;

import org.dw.ai.api.annotation.ApprovalRequired;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import quick.start.boot.json.api.JsonOperations;

/**
 * 已注册工具定义。
 */
final class RegisteredAgentTool {

    private final Supplier<Object> beanSupplier;

    private final Method method;

    private final AgentToolDescriptor descriptor;

    private final JsonOperations jsonOperations;

    private final Validator validator;

    private RegisteredAgentTool(Supplier<Object> beanSupplier, Method method, AgentToolDescriptor descriptor, JsonOperations jsonOperations,
                                Validator validator) {
        this.beanSupplier = beanSupplier;
        this.method = method;
        this.descriptor = descriptor;
        this.jsonOperations = jsonOperations;
        this.validator = validator;
    }

    static RegisteredAgentTool create(Object bean, Method method, AgentTool annotation, JsonOperations jsonOperations,
                                      Validator validator) {
        return create(() -> bean, method, annotation, jsonOperations, validator);
    }

    static RegisteredAgentTool create(Supplier<Object> beanSupplier, Method method, AgentTool annotation,
                                      JsonOperations jsonOperations, Validator validator) {
        ApprovalRequired approvalRequired = method.getAnnotation(ApprovalRequired.class);
        if (approvalRequired == null) {
            approvalRequired = method.getDeclaringClass().getAnnotation(ApprovalRequired.class);
        }
        String toolName = annotation.name().isBlank() ? method.getName() : annotation.name().trim();
        AgentToolApprovalMode approvalMode = annotation.approvalMode();
        if (approvalMode == AgentToolApprovalMode.NONE && approvalRequired != null) {
            approvalMode = AgentToolApprovalMode.REQUIRED;
        }
        AgentToolDescriptor descriptor = new AgentToolDescriptor(toolName, annotation.description(),
                ToolSchemaSupport.buildInputSchema(method, jsonOperations), annotation.returnDirect(),
                annotation.group(), annotation.riskLevel(), annotation.timeoutMillis(), annotation.idempotent(),
                approvalMode, approvalRequired == null ? null : approvalRequired.message());
        return new RegisteredAgentTool(beanSupplier, method, descriptor, jsonOperations, validator);
    }

    AgentToolDescriptor descriptor() {
        return this.descriptor;
    }

    AgentToolCallResult execute(AgentToolCallRequest request, AgentToolExecutionContext context) {
        try {
            Object bean = this.beanSupplier.get();
            Method invocableMethod = resolveInvocableMethod(bean);
            invocableMethod.setAccessible(true);
            Object[] arguments = ToolSchemaSupport.resolveInvocationArguments(invocableMethod, request.argumentsJson(), context,
                    this.jsonOperations);
            String validationError = validate(bean, invocableMethod, arguments);
            if (validationError != null) {
                return new AgentToolCallResult(request.id(), request.toolName(), null, false, validationError);
            }
            Object result = invocableMethod.invoke(bean, arguments);
            return new AgentToolCallResult(request.id(), request.toolName(), this.jsonOperations.toJson(result), true, null);
        }
        catch (InvocationTargetException ex) {
            Throwable target = ex.getTargetException() == null ? ex : ex.getTargetException();
            return new AgentToolCallResult(request.id(), request.toolName(), null, false, target.getMessage());
        }
        catch (Exception ex) {
            return new AgentToolCallResult(request.id(), request.toolName(), null, false, ex.getMessage());
        }
    }

    private Method resolveInvocableMethod(Object bean) throws NoSuchMethodException {
        if (this.method.getDeclaringClass().isAssignableFrom(bean.getClass())) {
            return this.method;
        }
        return bean.getClass().getMethod(this.method.getName(), this.method.getParameterTypes());
    }

    private String validate(Object bean, Method invocableMethod, Object[] arguments) {
        if (this.validator == null || arguments == null) {
            return null;
        }
        ExecutableValidator executableValidator = this.validator.forExecutables();
        Set<ConstraintViolation<Object>> parameterViolations = executableValidator.validateParameters(bean, invocableMethod, arguments);
        if (!parameterViolations.isEmpty()) {
            return parameterViolations.stream()
                    .findFirst()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .orElse("工具参数校验失败");
        }
        for (Object argument : arguments) {
            if (argument == null) {
                continue;
            }
            Set<ConstraintViolation<Object>> violations = this.validator.validate(argument);
            if (!violations.isEmpty()) {
                return violations.stream()
                        .findFirst()
                        .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                        .orElse("工具参数校验失败");
            }
        }
        return null;
    }

}
