# quick-start-boot-ai-model-zhipu-starter

`quick-start-boot-ai-model-zhipu-starter` 的定位是：**基于 Spring AI 官方 ZhiPuAI starter 接入智谱模型能力**。

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-model-zhipu-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 最小配置

```yaml
spring:
  ai:
    zhipuai:
      api-key: ${ZHIPU_API_KEY}
      chat:
        options:
          model: glm-4-plus
      embedding:
        options:
          model: embedding-3
```

## 说明

- 这个 starter 直接复用 Spring AI 官方的 ZhiPuAI 模型自动装配。
- 业务侧仍然只依赖 `ModelGateway`，不用直接依赖智谱 SDK 类型。
