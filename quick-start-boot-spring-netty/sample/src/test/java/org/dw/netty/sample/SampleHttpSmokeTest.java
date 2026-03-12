package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.dw.netty.sample.service.SampleSessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sample HTTP 最小冒烟测试。
 * <p>
 * 使用真实 Spring Boot 上下文验证示例控制层、业务编排层和基础状态服务的最小链路。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SampleHttpSmokeTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate testRestTemplate;

    @Autowired
    private SampleSessionService sampleSessionService;

    @AfterEach
    void tearDown() {
        sampleSessionService.logout("dw");
        sampleSessionService.logout("dw1");
    }

    @Test
    void shouldCompleteSampleHttpSmokeFlow() {
        ResponseEntity<Map> healthResponse = testRestTemplate.getForEntity(url("/api/health"), Map.class);
        assertThat(healthResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(healthResponse.getBody()).containsEntry("status", "UP");

        ResponseEntity<Map> testResponse = testRestTemplate.getForEntity(url("/api/test"), Map.class);
        assertThat(testResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(testResponse.getBody()).containsEntry("message", "Sample 示例服务运行正常");

        ResponseEntity<Map> loginResponse = testRestTemplate.postForEntity(url("/api/login/dw"), null, Map.class);
        assertThat(loginResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(loginResponse.getBody()).containsEntry("success", true);
        assertThat(loginResponse.getBody()).containsEntry("username", "dw");

        ResponseEntity<Map> userInfoResponse = testRestTemplate.getForEntity(url("/api/user/dw"), Map.class);
        assertThat(userInfoResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(userInfoResponse.getBody()).containsEntry("username", "dw");
        assertThat(userInfoResponse.getBody()).containsKey("sessionId");
    }

    @Test
    void shouldEnforceCommandSemanticsOverHttp() {
        ResponseEntity<Map> directMessageWithoutLoginResponse = testRestTemplate.postForEntity(
                url("/api/send/dw1"),
                Map.of("username", "dw", "content", "hello"),
                Map.class);
        assertThat(directMessageWithoutLoginResponse.getStatusCode().is4xxClientError()).isTrue();
        assertThat(directMessageWithoutLoginResponse.getBody()).containsEntry("error", "发送者不在线");

        ResponseEntity<Map> loginDwResponse = testRestTemplate.postForEntity(url("/api/login/dw"), null, Map.class);
        assertThat(loginDwResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(loginDwResponse.getBody()).containsEntry("username", "dw");

        ResponseEntity<Map> directMessageOfflineTargetResponse = testRestTemplate.postForEntity(
                url("/api/send/dw1"),
                Map.of("username", "dw", "content", "hello"),
                Map.class);
        assertThat(directMessageOfflineTargetResponse.getStatusCode().is4xxClientError()).isTrue();
        assertThat(directMessageOfflineTargetResponse.getBody()).containsEntry("error", "目标用户不在线");

        ResponseEntity<Map> broadcastResponse = testRestTemplate.postForEntity(
                url("/api/broadcast"),
                Map.of("username", "dw", "content", "hello"),
                Map.class);
        assertThat(broadcastResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(broadcastResponse.getBody()).containsEntry("success", true);

        ResponseEntity<Map> loginDw1Response = testRestTemplate.postForEntity(url("/api/login/dw1"), null, Map.class);
        assertThat(loginDw1Response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(loginDw1Response.getBody()).containsEntry("username", "dw1");

        ResponseEntity<Map> directMessageSuccessResponse = testRestTemplate.postForEntity(
                url("/api/send/dw1"),
                Map.of("username", "dw", "content", "hello"),
                Map.class);
        assertThat(directMessageSuccessResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(directMessageSuccessResponse.getBody()).containsEntry("success", true);
        assertThat(directMessageSuccessResponse.getBody()).containsEntry("targetUser", "dw1");
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
