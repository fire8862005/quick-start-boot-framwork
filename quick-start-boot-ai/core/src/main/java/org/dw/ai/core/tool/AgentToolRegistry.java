package org.dw.ai.core.tool;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import jakarta.validation.Validator;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import quick.start.boot.json.api.JsonOperations;

/**
 * 工具注册表，负责持有已注册工具并执行调用。
 * <p>
 * 这里刻意只保留“工具定义注册 + 调用”语义，不再直接承担 Spring Bean 扫描职责。
 */
public class AgentToolRegistry {

    private final Map<String, RegisteredAgentTool> toolsByName;

    public AgentToolRegistry(Collection<Object> beans, JsonOperations jsonOperations, Validator validator) {
        this(fromCandidates(new ReflectionAgentToolCandidateResolver().resolve(beans), jsonOperations, validator).toolsByName);
    }

    private AgentToolRegistry(Map<String, RegisteredAgentTool> toolsByName) {
        this.toolsByName = Map.copyOf(toolsByName);
    }

    /**
     * 由外部适配层先完成工具候选项发现，再统一构建注册表。
     *
     * @param candidates      已发现的工具候选项
     * @param jsonOperations  JSON 读写器
     * @param validator       参数校验器
     * @return 工具注册表
     */
    public static AgentToolRegistry fromCandidates(Collection<ToolMethodCandidate> candidates,
                                                   JsonOperations jsonOperations,
                                                   Validator validator) {
        Map<String, RegisteredAgentTool> mappings = new LinkedHashMap<>();
        for (ToolMethodCandidate candidate : candidates) {
            RegisteredAgentTool registeredTool = RegisteredAgentTool.create(candidate.beanSupplier(),
                    candidate.method(), candidate.annotation(), jsonOperations, validator);
            registerMapping(mappings, registeredTool, candidate.source(), candidate.method());
        }
        return new AgentToolRegistry(mappings);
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

    private static void registerMapping(Map<String, RegisteredAgentTool> mappings,
                                        RegisteredAgentTool registeredTool,
                                        String source,
                                        Method method) {
        String toolName = registeredTool.descriptor().name();
        RegisteredAgentTool previous = mappings.putIfAbsent(toolName, registeredTool);
        if (previous != null) {
            throw new IllegalStateException("检测到重复工具名: " + toolName + "，来源=" + source + "#" + method.getName());
        }
    }

    /**
     * 由外部适配层构造的工具候选项。
     *
     * @param beanSupplier 候选工具对应的 Bean 获取方式
     * @param method       工具方法
     * @param annotation   工具注解
     * @param source       候选来源说明，便于冲突排查
     */
    public record ToolMethodCandidate(Supplier<Object> beanSupplier,
                                      Method method,
                                      AgentTool annotation,
                                      String source) {

        public ToolMethodCandidate {
            Objects.requireNonNull(beanSupplier, "beanSupplier");
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(annotation, "annotation");
            Objects.requireNonNull(source, "source");
        }
    }

}
