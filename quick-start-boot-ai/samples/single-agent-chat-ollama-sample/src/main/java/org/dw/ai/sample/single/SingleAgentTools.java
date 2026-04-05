package org.dw.ai.sample.single;

import java.time.OffsetDateTime;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.springframework.stereotype.Component;

/**
 * 单 Agent 样例工具。
 */
@Component
public class SingleAgentTools {

    @AgentTool(description = "获取当前时间。用户明确询问时间、日期或时区时调用。",
            group = "system",
            riskLevel = AgentToolRiskLevel.LOW,
            timeoutMillis = 2_000,
            idempotent = true)
    public TimeResult getCurrentTime() {
        return new TimeResult(OffsetDateTime.now().toString());
    }

    public record TimeResult(String now) {
    }

}
