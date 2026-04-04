# quick-start-boot-ai-model-dashscope-starter

`quick-start-boot-ai-model-dashscope-starter` 的定位是：**通过 OpenAI-compatible 路线接入阿里云 DashScope / 百炼模型能力**。

当前实现策略是：

- 直接复用 `quick-start-boot-ai-model-openai-starter`
- 通过 DashScope 的 OpenAI-compatible 接口提供 `ChatModel + EmbeddingModel`
- 不额外引入第二套模型抽象

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-model-dashscope-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 最小配置

```yaml
spring:
  ai:
    openai:
      base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
      api-key: ${DASHSCOPE_API_KEY}
      chat:
        options:
          model: qwen-plus
      embedding:
        options:
          model: text-embedding-v3
```

## 说明

- 这个 starter 本身不重新实现模型接入逻辑，而是把 DashScope 作为 OpenAI-compatible 提供方来使用。
- 如果你已经在项目里用过 `quick-start-boot-ai-model-openai-starter`，迁移到 DashScope 主要就是替换 `base-url` 和模型名。
