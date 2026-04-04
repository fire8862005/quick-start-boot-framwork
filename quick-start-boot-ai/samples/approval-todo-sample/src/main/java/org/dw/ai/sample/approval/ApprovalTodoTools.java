package org.dw.ai.sample.approval;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.springframework.stereotype.Component;

/**
 * 审批待办样例工具。
 */
@Component
public class ApprovalTodoTools {

    private final List<TodoItem> items = new CopyOnWriteArrayList<>();

    @AgentTool(description = "创建一条待办事项。只有用户明确要求记录待办时才调用。",
            group = "todo",
            riskLevel = AgentToolRiskLevel.MEDIUM,
            timeoutMillis = 3_000)
    public TodoItem createTodo(CreateTodoRequest request, AgentToolExecutionContext context) {
        TodoItem item = new TodoItem(context.sessionId(), request.title());
        this.items.add(item);
        return item;
    }

    @AgentTool(description = "列出当前会话中的待办事项。",
            group = "todo",
            riskLevel = AgentToolRiskLevel.LOW,
            timeoutMillis = 2_000,
            idempotent = true)
    public List<TodoItem> listTodos(AgentToolExecutionContext context) {
        return this.items.stream()
                .filter(item -> item.sessionId().equals(context.sessionId()))
                .toList();
    }

    public record CreateTodoRequest(@AgentToolParam(description = "待办标题") String title) {
    }

    public record TodoItem(String sessionId, String title) {
    }

}
