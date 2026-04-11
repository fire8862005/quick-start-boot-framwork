package org.dw.ai.web;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.web.autoconfigure.QuickAiWebAutoConfiguration;
import org.dw.ai.web.dto.AgentSseEvent;
import org.dw.ai.web.service.QuickAiSseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 保护 SSE 入口的最小行为，避免后续做依赖收紧时把流式输出链路改坏。
 */
@SpringBootTest(properties = {
        "quick.ai.web.enabled=true",
        "quick.ai.approval.web.enabled=false",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2,"
                + "org.dw.ai.orchestration.liteflow.autoconfigure.QuickAiLiteflowAutoConfiguration"
})
@AutoConfigureMockMvc
class QuickAiSseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AgentGateway agentGateway;

    @MockitoBean
    private QuickAiSseService quickAiSseService;

    @Test
    void shouldExposeSseRunEndpoint() throws Exception {
        SseEmitter emitter = new SseEmitter();
        AgentResponse response = new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null, null);
        emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", response)));
        emitter.complete();
        when(this.quickAiSseService.startStream(any())).thenReturn(emitter);

        MvcResult result = this.mockMvc.perform(post("/quick-ai/api/runs/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workflowId\":\"wf-1\",\"ownerId\":\"u1\",\"sessionId\":\"s1\",\"input\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        this.mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("final_message")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ok")));
    }

    @SpringBootApplication
    @ImportAutoConfiguration(QuickAiWebAutoConfiguration.class)
    static class TestApplication {
    }

}
