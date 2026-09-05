package org.dw.netty.sample.controller;

import java.util.Map;
import java.util.concurrent.CompletionStage;

import org.dw.netty.sample.service.SampleCommandService;
import org.dw.netty.sample.service.SampleQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * 示例控制器。
 * <p>
 * 当前控制器只负责 HTTP 参数适配与响应映射， 查询型与命令型业务编排分别委托给独立的 Sample 服务。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SampleController {

    private final SampleQueryService sampleQueryService;

    private final SampleCommandService sampleCommandService;

    /**
     * 健康检查。
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(sampleQueryService.getHealthSummary());
    }

    /**
     * 获取连接状态。
     */
    @GetMapping("/connections")
    public ResponseEntity<Map<String, Object>> getConnections() {
        return ResponseEntity.ok(sampleQueryService.getConnectionSummary());
    }

    /**
     * 发送消息给指定用户。
     */
    @PostMapping("/send/{targetUser}")
    public CompletionStage<ResponseEntity<Map<String, Object>>> sendMessage(@PathVariable String targetUser,
            @RequestBody Map<String, Object> request) {
        // Sample 容忍 username / sender 两种字段名，方便手工 curl 或脚本快速调试。
        String sender = firstNonBlank((String) request.get("username"), (String) request.get("sender"));
        return sampleCommandService.sendDirectMessage(sender, targetUser, (String) request.get("content"))
            .thenApply(ResponseEntity::ok);
    }

    /**
     * 广播消息。
     */
    @PostMapping("/broadcast")
    public CompletionStage<ResponseEntity<Map<String, Object>>> broadcastMessage(
            @RequestBody Map<String, Object> request) {
        return sampleCommandService.broadcastMessage((String) request.get("username"), (String) request.get("content"))
            .thenApply(ResponseEntity::ok);
    }

    /**
     * 获取用户信息。
     */
    @GetMapping("/user/{username}")
    public ResponseEntity<Map<String, Object>> getUserInfo(@PathVariable String username) {
        Map<String, Object> userInfo = sampleQueryService.getUserInfo(username);
        if (userInfo == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(userInfo);
    }

    /**
     * 强制用户下线。
     */
    @PostMapping("/user/{username}/logout")
    public CompletionStage<ResponseEntity<Map<String, Object>>> forceLogout(@PathVariable String username) {
        return sampleCommandService.forceLogout(username).thenApply(ResponseEntity::ok);
    }

    /**
     * 测试接口。
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        return ResponseEntity.ok(sampleQueryService.getTestSummary());
    }

    /**
     * 模拟登录消息发送（测试接口）。
     */
    @PostMapping("/login/{username}")
    public CompletionStage<ResponseEntity<Map<String, Object>>> login(@PathVariable String username) {
        // 这里不是直接调用 Sample 登录服务，而是走“模拟发送登录消息”的方式，
        // 目的是让 HTTP 侧也能触发与 Netty 客户端相同的业务链路。
        return sampleCommandService.mockLogin(username).thenApply(ResponseEntity::ok);
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.trim().isEmpty()) {
            return first;
        }
        if (second != null && !second.trim().isEmpty()) {
            return second;
        }
        return null;
    }

}
