# quick-start-boot-ai-evaluation-starter

`quick-start-boot-ai-evaluation-starter` 的定位是：**为 AI 骨架提供轻量级运行评测与 Prompt Trace 能力**。

当前聚焦这些基础指标：

- run 成功率
- tool 命中率
- memory 命中率
- prompt trace 记录

它不会替代完整离线评测平台，而是用于：

- 日常调试
- 样例验证
- 基础运行质量观察

## 最小接入

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-ai-evaluation-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 当前能力

- 通过 `AgentEventListener` 监听运行时事件
- 汇总 run/tool/memory 基础统计
- 记录模型调用时的 prompt trace
- 暴露统一查询服务，供后续 Web starter 或业务自定义接口使用
