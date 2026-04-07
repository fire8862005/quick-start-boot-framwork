package org.dw.ai.web.controller;

import jakarta.validation.Valid;
import org.dw.ai.web.dto.AgentRunRequest;
import org.dw.ai.web.dto.ResumeRunRequest;
import org.dw.ai.web.service.QuickAiSseService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 标准 SSE 接口模板。
 */
@RestController
@RequestMapping("${quick.ai.web.base-path:/quick-ai/api}/runs")
public class QuickAiSseController {

    private final QuickAiSseService quickAiSseService;

    public QuickAiSseController(QuickAiSseService quickAiSseService) {
        this.quickAiSseService = quickAiSseService;
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter startStream(@Valid @RequestBody AgentRunRequest request) {
        return this.quickAiSseService.startStream(request);
    }

    @PostMapping(value = "/{runId}/resume/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter resumeStream(@PathVariable String runId, @Valid @RequestBody ResumeRunRequest request) {
        return this.quickAiSseService.resumeStream(runId, request);
    }

}
