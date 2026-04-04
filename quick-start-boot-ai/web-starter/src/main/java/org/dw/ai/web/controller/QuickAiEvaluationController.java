package org.dw.ai.web.controller;

import java.util.List;

import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评测查询接口模板。
 */
@RestController
@ConditionalOnBean(AgentEvaluationService.class)
@RequestMapping("${quick.ai.web.base-path:/quick-ai/api}/evaluation")
public class QuickAiEvaluationController {

    private final AgentEvaluationService evaluationService;

    public QuickAiEvaluationController(AgentEvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @GetMapping("/summary")
    public AgentEvaluationSummary summary() {
        return this.evaluationService.summary();
    }

    @GetMapping("/prompt-traces")
    public List<AgentPromptTraceRecord> promptTraces() {
        return this.evaluationService.promptTraces();
    }

    @GetMapping("/prompt-traces/{runId}")
    public List<AgentPromptTraceRecord> promptTraces(@PathVariable String runId) {
        return this.evaluationService.promptTraces(runId);
    }

}
