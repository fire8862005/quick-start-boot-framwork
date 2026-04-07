package org.dw.ai.web.service;

import java.util.List;

import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;
import org.springframework.http.HttpHeaders;

/**
 * Evaluation 调试查询服务。
 * <p>
 * 统一收口 evaluation 接口的鉴权与查询逻辑，避免调试入口默认裸露。
 */
public class QuickAiEvaluationQueryService {

    private final AgentEvaluationService evaluationService;

    private final EvaluationWebRequestAuthorizer requestAuthorizer;

    public QuickAiEvaluationQueryService(AgentEvaluationService evaluationService,
                                         EvaluationWebRequestAuthorizer requestAuthorizer) {
        this.evaluationService = evaluationService;
        this.requestAuthorizer = requestAuthorizer;
    }

    public AgentEvaluationSummary summary(HttpHeaders headers) {
        authorize(headers);
        return this.evaluationService.summary();
    }

    public List<AgentPromptTraceRecord> promptTraces(HttpHeaders headers) {
        authorize(headers);
        return this.evaluationService.promptTraces();
    }

    public List<AgentPromptTraceRecord> promptTraces(String runId, HttpHeaders headers) {
        authorize(headers);
        return this.evaluationService.promptTraces(runId);
    }

    private void authorize(HttpHeaders headers) {
        this.requestAuthorizer.authorize(headers);
    }

}
