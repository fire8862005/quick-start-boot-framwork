package org.dw.ai.sample.approvalnotifier;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.springframework.stereotype.Component;

/**
 * 审批通知聚合样例工具。
 */
@Component
public class ApprovalNotifierTools {

    private final List<ApprovalTodo> items = new CopyOnWriteArrayList<>();

    @AgentTool(description = "创建一条审批演示待办。只有审批通过后才应调用。",
            group = "approval-demo",
            riskLevel = AgentToolRiskLevel.MEDIUM,
            timeoutMillis = 3_000)
    public ApprovalTodo createApprovalTodo(CreateApprovalTodoRequest request, AgentToolExecutionContext context) {
        ApprovalTodo todo = new ApprovalTodo(context.sessionId(), request.title(), LocalDateTime.now());
        this.items.add(todo);
        return todo;
    }

    @AgentTool(description = "列出当前会话中的审批演示待办。",
            group = "approval-demo",
            riskLevel = AgentToolRiskLevel.LOW,
            timeoutMillis = 2_000,
            idempotent = true)
    public List<ApprovalTodo> listApprovalTodos(AgentToolExecutionContext context) {
        return this.items.stream()
                .filter(item -> item.sessionId().equals(context.sessionId()))
                .toList();
    }

    public record CreateApprovalTodoRequest(@AgentToolParam(description = "审批待办标题") String title) {
    }

    public record ApprovalTodo(String sessionId, String title, LocalDateTime createdAt) {
    }

}
