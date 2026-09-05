package org.dw.netty.sample.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.netty.sample.service.SampleCommandService;
import org.dw.netty.sample.service.SampleQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class SampleControllerTest {

    @Mock
    private SampleQueryService sampleQueryService;

    @Mock
    private SampleCommandService sampleCommandService;

    @InjectMocks
    private SampleController sampleController;

    @Test
    void shouldUsePathVariableAsTargetUserAndRequestUsernameAsSender() {
        Map<String, Object> serviceResponse = Map.of("success", true, "sender", "dw", "targetUser", "dw1");
        when(sampleCommandService.sendDirectMessage("dw", "dw1", "콱봤"))
            .thenReturn(CompletableFuture.completedFuture(serviceResponse));

        ResponseEntity<Map<String, Object>> response = sampleController
            .sendMessage("dw1", Map.of("username", "dw", "content", "콱봤"))
            .toCompletableFuture()
            .join();

        verify(sampleCommandService).sendDirectMessage("dw", "dw1", "콱봤");
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).containsEntry("sender", "dw");
        assertThat(response.getBody()).containsEntry("targetUser", "dw1");
    }

    @Test
    void shouldDelegateMockLoginToCommandService() {
        Map<String, Object> serviceResponse = Map.of("username", "dw1", "password", "456");
        when(sampleCommandService.mockLogin("dw1")).thenReturn(CompletableFuture.completedFuture(serviceResponse));

        ResponseEntity<Map<String, Object>> response = sampleController.login("dw1").toCompletableFuture().join();

        verify(sampleCommandService).mockLogin("dw1");
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).containsEntry("username", "dw1");
        assertThat(response.getBody()).containsEntry("password", "456");
    }

}
