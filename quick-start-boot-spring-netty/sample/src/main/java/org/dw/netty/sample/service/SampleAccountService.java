package org.dw.netty.sample.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * 示例账号服务。
 * <p>
 * 负责维护 Sample 工程内置的演示账号与认证逻辑，
 * 明确这是示例业务数据，而不是框架默认用户模型。
 */
@Slf4j
@Service
public class SampleAccountService {

    private final Map<String, String> sampleCredentials = Map.of(
            "dw", "123",
            "dw1", "456",
            "dw2", "789");

    /**
     * 校验示例账号密码。
     */
    public boolean authenticate(String username, String password) {
        String storedPassword = sampleCredentials.get(username);
        boolean authenticated = storedPassword != null && storedPassword.equals(password);
        if (authenticated) {
            log.info("示例账号 {} 登录校验通过", username);
        } else {
            log.warn("示例账号 {} 登录校验失败", username);
        }
        return authenticated;
    }

    /**
     * 获取示例账号的内置密码。
     */
    public String getSamplePassword(String username) {
        return sampleCredentials.get(username);
    }

    /**
     * 获取当前支持的示例账号列表。
     */
    public List<String> getSupportedUsernames() {
        return List.copyOf(sampleCredentials.keySet());
    }
}
