package org.dw.ai.core.tool;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import org.dw.ai.api.annotation.ApprovalRequired;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.core.support.DefaultJsonOperations;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证工具注册表在纯运行时语义下的核心行为。
 */
class AgentToolRegistryTest {

    @Test
    void shouldMarkScalarAndPojoFieldsAsRequiredByDefault() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(
                List.of(new SchemaToolBean()),
                jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());

        AgentToolDescriptor scalarTool = registry.getDescriptor("scalarTool");
        AgentToolDescriptor pojoTool = registry.getDescriptor("pojoTool");

        assertThat(scalarTool.inputSchema()).contains("\"required\":[\"message\",\"count\"]");
        assertThat(pojoTool.inputSchema()).contains("\"required\":[\"message\",\"count\"]");
    }

    @Test
    void shouldValidateMethodParametersAndMapApprovalRequiredAnnotation() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(
                List.of(new ValidationToolBean(), new ApprovalAnnotationToolBean()),
                jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());

        AgentToolCallResult invalid = registry.execute(
                new AgentToolCallRequest("tc-1", "validatedTool", "{\"message\":\"\"}"),
                new AgentToolExecutionContext("run-1", "wf-1", "u1", "s1", "node-1"));

        assertThat(invalid.success()).isFalse();
        assertThat(invalid.errorMessage()).contains("message");
        assertThat(registry.getDescriptor("approvalTool").approvalMode()).isEqualTo(AgentToolApprovalMode.REQUIRED);
    }

    @Test
    void shouldResolveToolDeclaredOnInterface() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(
                List.of(new InterfaceDeclaredToolBean()),
                jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());

        AgentToolDescriptor descriptor = registry.getDescriptor("interfaceTool");

        assertThat(descriptor).isNotNull();
        AgentToolCallResult result = registry.execute(
                new AgentToolCallRequest("tc-2", "interfaceTool", "{\"message\":\"ok\"}"),
                new AgentToolExecutionContext("run-2", "wf-2", "u2", "s2", "node-2"));
        assertThat(result.success()).isTrue();
        assertThat(result.resultJson()).contains("ok");
    }

    static class SchemaToolBean {

        @AgentTool(name = "scalarTool", description = "标量参数工具")
        public String scalar(@AgentToolParam(description = "消息内容") String message,
                             @AgentToolParam(description = "数量") int count) {
            return message + count;
        }

        @AgentTool(name = "pojoTool", description = "对象参数工具")
        public String pojo(SchemaRequest request) {
            return request.message() + request.count();
        }
    }

    record SchemaRequest(@AgentToolParam(description = "消息内容") String message,
                         @AgentToolParam(description = "数量") int count) {
    }

    static class ValidationToolBean {

        @AgentTool(name = "validatedTool", description = "参数校验工具")
        public String validated(@NotBlank @AgentToolParam(description = "消息内容") String message) {
            return message;
        }
    }

    static class ApprovalAnnotationToolBean {

        @ApprovalRequired(message = "这个工具需要审批")
        @AgentTool(name = "approvalTool", description = "审批工具")
        public String approval() {
            return "ok";
        }
    }

    interface InterfaceDeclaredToolContract {

        @AgentTool(name = "interfaceTool", description = "接口上声明的工具")
        String call(@AgentToolParam(description = "消息内容") String message);
    }

    static class InterfaceDeclaredToolBean implements InterfaceDeclaredToolContract {

        @Override
        public String call(String message) {
            return message;
        }
    }

}
