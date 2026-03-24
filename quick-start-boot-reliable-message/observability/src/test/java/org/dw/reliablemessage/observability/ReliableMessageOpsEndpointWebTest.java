package org.dw.reliablemessage.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * reliableMessageOps Actuator Web 层验证。
 */
@SpringBootTest(
        classes = ReliableMessageOpsEndpointWebTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "management.endpoints.web.exposure.include=reliableMessageOps",
                "quick.reliable-message.ops.enabled=true",
                "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
        }
)
class ReliableMessageOpsEndpointWebTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @MockBean
    private ReliableMessageOpsService opsService;

    @Test
    void shouldExposeCurrentStateOnActuatorRootPath() {
        when(opsService.currentState()).thenReturn(Map.of("status", "ok", "source", "current"));

        ResponseEntity<String> response = restTemplate.getForEntity(url("/actuator/reliableMessageOps"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"ok\"");
        assertThat(response.getBody()).contains("\"source\":\"current\"");
        verify(opsService).currentState();
    }

    @Test
    void shouldBindParkedQueryParameters() {
        when(opsService.queryParked("digest-1", "listener-a", "group-a", "PARKED", 10))
                .thenReturn(Map.of("status", "ok"));

        ResponseEntity<String> response = restTemplate.getForEntity(
                url("/actuator/reliableMessageOps/parked?digest=digest-1&listenerId=listener-a&groupId=group-a&status=PARKED&limit=10"),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(opsService).queryParked("digest-1", "listener-a", "group-a", "PARKED", 10);
    }

    @Test
    void shouldBindPauseListenerWriteOperation() {
        when(opsService.pauseListener("listener-a")).thenReturn(Map.of("status", "ok", "message", "listener-paused"));

        ResponseEntity<String> response = restTemplate.exchange(
                url("/actuator/reliableMessageOps/pauseListener?listenerId=listener-a"),
                HttpMethod.POST,
                jsonRequest("{}"),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("listener-paused");
        verify(opsService).pauseListener("listener-a");
    }

    @Test
    void shouldBindReplayParkedWriteOperation() {
        when(opsService.replayParked("parked-1")).thenReturn(Map.of("status", "ok", "message", "parked-record-replayed"));

        ResponseEntity<String> response = restTemplate.exchange(
                url("/actuator/reliableMessageOps/replayParked?parkedId=parked-1"),
                HttpMethod.POST,
                jsonRequest("{}"),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("parked-record-replayed");
        verify(opsService).replayParked("parked-1");
    }

    @Test
    void shouldBindTriggerCompensationWriteOperation() {
        when(opsService.triggerCompensationNow()).thenReturn(Map.of("status", "ok", "message", "compensation-triggered"));

        ResponseEntity<String> response = restTemplate.exchange(
                url("/actuator/reliableMessageOps/triggerCompensationNow"),
                HttpMethod.POST,
                jsonRequest("{}"),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("compensation-triggered");
        verify(opsService).triggerCompensationNow();
    }

    private String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    private HttpEntity<String> jsonRequest(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    @SpringBootApplication
    static class TestApplication {

        @Bean
        ReliableMessageOpsEndpoint reliableMessageOpsEndpoint(ReliableMessageOpsService reliableMessageOpsService) {
            return new ReliableMessageOpsEndpoint(reliableMessageOpsService);
        }
    }
}
