package org.dw.ai.tool.governance;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.dw.ai.api.constant.ApprovalMetadataKeys;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.exception.AgentExecutionInterruptException;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.tool.governance.config.QuickAiToolGovernanceProperties;

/**
 * 统一处理工具执行前后的治理策略。
 */
public class GovernedToolInvocationHandler implements ToolInvocationHandler {

    private final Executor executor;

    private final ToolIdempotencyStore idempotencyStore;

    private final QuickAiToolGovernanceProperties properties;

    private final ApprovalGateway approvalGateway;

    public GovernedToolInvocationHandler(Executor executor,
                                         ToolIdempotencyStore idempotencyStore,
                                         QuickAiToolGovernanceProperties properties,
                                         ApprovalGateway approvalGateway) {
        this.executor = executor;
        this.idempotencyStore = idempotencyStore;
        this.properties = properties;
        this.approvalGateway = approvalGateway;
    }

    @Override
    public AgentToolCallResult execute(AgentState state,
                                       AgentToolRegistry registry,
                                       AgentToolCallRequest request,
                                       AgentToolExecutionContext context) {
        AgentToolDescriptor descriptor = registry.getDescriptor(request.toolName());
        if (descriptor == null) {
            return new AgentToolCallResult(request.id(), request.toolName(), null, false, "未找到工具: " + request.toolName());
        }
        String idempotencyKey = buildIdempotencyKey(state, request, descriptor);
        if (descriptor.idempotent() && this.properties.getIdempotency().isEnabled()) {
            AgentToolCallResult cached = this.idempotencyStore.get(idempotencyKey).orElse(null);
            if (cached != null) {
                return cached;
            }
        }
        if (isRejected(state, request.id())) {
            clearApprovalState(state, request.id());
            String message = "工具审批未通过: " + descriptor.name();
            if (this.properties.isStrictApproval()) {
                throw new IllegalStateException(message);
            }
            return new AgentToolCallResult(request.id(), request.toolName(), null, false, message);
        }
        if (requiresApproval(descriptor) && !isApproved(state, request.id())) {
            ApprovalRequest approvalRequest = buildApprovalRequest(state, request, descriptor, context);
            this.approvalGateway.submit(approvalRequest);
            state.putAttribute(AgentStateAttributeKeys.LAST_TOOL_GOVERNANCE,
                    descriptor.group() + "|" + descriptor.riskLevel().getCode() + "|" + LocalDateTime.now());
            throw new AgentExecutionInterruptException(InterruptType.APPROVAL, approvalRequest.message(), approvalRequest);
        }
        long timeoutMillis = descriptor.timeoutMillis() > 0 ? descriptor.timeoutMillis() : this.properties.getDefaultTimeoutMillis();
        AgentToolCallResult result = CompletableFuture.supplyAsync(() -> registry.execute(request, context), this.executor)
                .orTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .exceptionally(ex -> new AgentToolCallResult(request.id(), request.toolName(), null, false,
                        "工具执行超时或失败: " + ex.getMessage()))
                .join();
        if (descriptor.idempotent() && this.properties.getIdempotency().isEnabled() && result.success()) {
            this.idempotencyStore.put(idempotencyKey, result);
        }
        clearApprovalState(state, request.id());
        state.putAttribute(AgentStateAttributeKeys.LAST_TOOL_GOVERNANCE,
                descriptor.group() + "|" + descriptor.riskLevel().getCode() + "|" + LocalDateTime.now());
        return result;
    }

    private boolean requiresApproval(AgentToolDescriptor descriptor) {
        if (descriptor.approvalMode() == AgentToolApprovalMode.REQUIRED) {
            return true;
        }
        return descriptor.approvalMode() == AgentToolApprovalMode.AUTO
                && (descriptor.riskLevel() == AgentToolRiskLevel.HIGH || descriptor.riskLevel() == AgentToolRiskLevel.CRITICAL);
    }

    private boolean isApproved(AgentState state, String toolCallId) {
        return Boolean.TRUE.equals(state.getAttribute(AgentStateAttributeKeys.toolApprovalGranted(toolCallId)));
    }

    private boolean isRejected(AgentState state, String toolCallId) {
        return ApprovalDecision.REJECTED.equals(state.getAttribute(AgentStateAttributeKeys.toolApprovalDecision(toolCallId)));
    }

    private void clearApprovalState(AgentState state, String toolCallId) {
        state.removeAttribute(AgentStateAttributeKeys.toolApprovalGranted(toolCallId));
        state.removeAttribute(AgentStateAttributeKeys.toolApprovalDecision(toolCallId));
    }

    private ApprovalRequest buildApprovalRequest(AgentState state,
                                                 AgentToolCallRequest request,
                                                 AgentToolDescriptor descriptor,
                                                 AgentToolExecutionContext context) {
        String title = "工具审批：" + descriptor.name();
        String message = descriptor.approvalMessage() != null && !descriptor.approvalMessage().isBlank()
                ? descriptor.approvalMessage()
                : "工具 " + descriptor.name() + " 需要审批后才能执行，参数：" + request.argumentsJson();
        return new ApprovalRequest(
                AgentIds.newId(),
                context.runId(),
                context.workflowId(),
                title,
                message,
                LocalDateTime.now(),
                Map.of(
                        ApprovalMetadataKeys.APPROVAL_KIND, ApprovalMetadataKeys.APPROVAL_KIND_TOOL,
                        ApprovalMetadataKeys.TOOL_NAME, descriptor.name(),
                        ApprovalMetadataKeys.TOOL_CALL_ID, request.id(),
                        "riskLevel", descriptor.riskLevel().getCode(),
                        "group", descriptor.group(),
                        "nodeId", context.currentNodeId()));
    }

    private String buildIdempotencyKey(AgentState state, AgentToolCallRequest request, AgentToolDescriptor descriptor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((state.getRunId() + "|" + descriptor.name() + "|" + request.argumentsJson()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        }
        catch (Exception ex) {
            return state.getRunId() + "|" + descriptor.name() + "|" + request.argumentsJson();
        }
    }

}
