# quick-start-boot-ai-model-ollama-starter

`quick-start-boot-ai-model-ollama-starter` 的定位是：**基于 Spring AI 官方 Ollama starter 接入本地或远程 Ollama 模型**。

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-model-ollama-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 最小配置

```yaml
spring:
  ai:
    ollama:
      base-url: http://localhost:11434
      chat:
        options:
          model: qwen2.5:7b
      embedding:
        options:
          model: nomic-embed-text
```

## 说明

- 这个 starter 会复用 Spring AI 官方的 Ollama 模型自动装配。
- 框架对业务侧仍然只暴露 `ModelGateway`，不会把 Ollama 类型直接泄漏给业务代码。
