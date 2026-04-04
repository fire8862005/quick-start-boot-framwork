package org.dw.ai.evaluation;

import java.util.List;

import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;

/**
 * 评测查询服务。
 */
public interface AgentEvaluationService {

    AgentEvaluationSummary summary();

    List<AgentPromptTraceRecord> promptTraces();

    List<AgentPromptTraceRecord> promptTraces(String runId);

}
