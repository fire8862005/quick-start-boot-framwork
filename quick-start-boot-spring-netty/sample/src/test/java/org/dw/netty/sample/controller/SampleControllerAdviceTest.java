package org.dw.netty.sample.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.netty.sample.service.SampleCommandService;
import org.dw.netty.sample.service.SampleQueryService;
import org.dw.netty.sample.service.SampleRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class SampleControllerAdviceTest {

    @Mock
    private SampleQueryService sampleQueryService;

    @Mock
    private SampleCommandService sampleCommandService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SampleController sampleController = new SampleController(sampleQueryService, sampleCommandService);
        this.mockMvc = MockMvcBuilders.standaloneSetup(sampleController)
            .setControllerAdvice(new SampleControllerAdvice())
            .build();
    }

    @Test
    void shouldReturnBadRequestForSampleRequestException() throws Exception {
        when(sampleCommandService.mockLogin("nobody"))
                .thenThrow(new SampleRequestException(Map.of("error", "示例账号不存在", "timestamp", 1L)));

        mockMvc.perform(post("/api/login/nobody")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("示例账号不存在"));
    }

    @Test
    void shouldReturnBadRequestWhenDirectMessageSenderOffline() throws Exception {
        when(sampleCommandService.sendDirectMessage("dw", "dw1", "hello"))
                .thenThrow(new SampleRequestException(Map.of(
                        "error", "发送者不在线",
                        "sender", "dw",
                        "timestamp", 1L)));

        mockMvc.perform(post("/api/send/dw1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dw\",\"content\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("发送者不在线"))
                .andExpect(jsonPath("$.sender").value("dw"));
    }

    @Test
    void shouldReturnBadRequestWhenDirectMessageTargetOffline() throws Exception {
        when(sampleCommandService.sendDirectMessage("dw", "dw1", "hello"))
                .thenReturn(CompletableFuture.failedFuture(new SampleRequestException(Map.of(
                        "error", "目标用户不在线",
                        "targetUser", "dw1",
                        "timestamp", 1L))));

        MvcResult asyncResult = mockMvc.perform(post("/api/send/dw1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dw\",\"content\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(asyncResult))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("目标用户不在线"))
                .andExpect(jsonPath("$.targetUser").value("dw1"));
    }

    @Test
    void shouldReturnBadRequestWhenBroadcastSenderOffline() throws Exception {
        when(sampleCommandService.broadcastMessage("dw", "hello"))
                .thenThrow(new SampleRequestException(Map.of(
                        "error", "发送者不在线",
                        "username", "dw",
                        "timestamp", 1L)));

        mockMvc.perform(post("/api/broadcast")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dw\",\"content\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("发送者不在线"))
                .andExpect(jsonPath("$.username").value("dw"));
    }

    @Test
    void shouldReturnBadRequestWhenForceLogoutUserOffline() throws Exception {
        when(sampleCommandService.forceLogout("dw"))
                .thenThrow(new SampleRequestException(Map.of(
                        "error", "示例用户不在线",
                        "username", "dw",
                        "timestamp", 1L)));

        mockMvc.perform(post("/api/user/dw/logout")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("示例用户不在线"))
                .andExpect(jsonPath("$.username").value("dw"));
    }

    @Test
    void shouldReturnInternalServerErrorForUnexpectedException() throws Exception {
        when(sampleCommandService.broadcastMessage("dw", "hello"))
                .thenThrow(new IllegalStateException("广播失败"));

        mockMvc.perform(post("/api/broadcast")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dw\",\"content\":\"hello\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("服务处理失败: 广播失败"));
    }

}
