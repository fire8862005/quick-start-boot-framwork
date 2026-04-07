package org.dw.ai.web.controller;

import java.util.List;

import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;
import org.dw.ai.web.service.QuickAiEvaluationQueryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评测查询接口模板。
 */
@RestController
@ConditionalOnBean(QuickAiEvaluationQueryService.class)
@RequestMapping("${quick.ai.web.base-path:/quick-ai/api}/evaluation")
public class QuickAiEvaluationController {

    private final QuickAiEvaluationQueryService evaluationQueryService;

    public QuickAiEvaluationController(QuickAiEvaluationQueryService evaluationQueryService) {
        this.evaluationQueryService = evaluationQueryService;
    }

    @GetMapping("/summary")
    public AgentEvaluationSummary summary(@RequestHeader HttpHeaders headers) {
        return this.evaluationQueryService.summary(headers);
    }

    @GetMapping("/prompt-traces")
    public List<AgentPromptTraceRecord> promptTraces(@RequestHeader HttpHeaders headers) {
        return this.evaluationQueryService.promptTraces(headers);
    }

    @GetMapping("/prompt-traces/{runId}")
    public List<AgentPromptTraceRecord> promptTraces(@PathVariable String runId,
                                                     @RequestHeader HttpHeaders headers) {
        return this.evaluationQueryService.promptTraces(runId, headers);
    }

}
