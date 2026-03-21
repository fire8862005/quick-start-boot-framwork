# quick-start-boot-observability

`quick-start-boot-observability` 是 `quick-start-boot` 的平台级公共可观测性底座。

它的职责不是替某个模块定义领域指标，而是统一整个平台的观测接法、命名约束和基础 Bean。

## 1. 模块定位

平台层只解决这几类共通问题：

- 统一 `MeterRegistry / ObservationRegistry` 自动装配
- 统一 Spring Boot Actuator / Prometheus / OTLP 接法
- 统一日志 MDC 键命名
- 统一低基数 / 高基数标签扩展 SPI

平台层明确**不做**这些事情：

- 不定义 `reliable-message`、`mqtt`、`cache` 这类领域指标名
- 不直接暴露某个领域的 health 结构
- 不绑定 HertzBeat 之类外部平台 SDK

这样做的原因是：

- 避免 `reliable-message` 反向变成 MQTT / Cache / Netty 的公共父依赖
- 后续每个模块都能复用同一套可观测性底座，而不是各自重复造轮子

## 2. 模块结构

当前固定拆成 3 个子模块：

- `api`
  - 放公共 SPI 与常量
  - 例如：
    - `QuickObservabilityTagCustomizer`
    - `QuickObservationConventions`
    - `QuickMdcKeys`
- `autoconfigure`
  - 放基础 Bean 自动装配
  - 例如：
    - `MeterRegistry`
    - `ObservationRegistry`
    - `QuickMdcSupport`
- `starter`
  - 作为业务方直接依赖入口
  - 聚合 `spring-boot-starter-actuator`、Micrometer、OTel 相关依赖

## 3. 推荐接入方式

业务方通常不直接依赖 `api` 或 `autoconfigure`，而是直接引入：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-observability-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

如果某个领域模块已经提供自己的 observability starter，则推荐组合为：

- 平台底座：`quick-start-boot-observability-starter`
- 领域层：例如 `quick-start-boot-reliable-message-observability-starter`

## 4. 最小配置

平台层自己的配置尽量保持收敛，当前固定关注两类：

```yaml
quick:
  observability:
    # 平台级可观测性总开关；默认 true。
    enabled: true
    # 是否开启 MDC 关联；默认 true。
    log-correlation-enabled: true

management:
  endpoints:
    web:
      # 业务至少建议暴露 health / metrics；如果接 Prometheus，再额外暴露 prometheus。
      exposure:
        include: health,metrics,prometheus
  endpoint:
    health:
      # 联调阶段建议开启详情，便于查看各领域模块 health 子项。
      show-details: always
  prometheus:
    metrics:
      export:
        # 对接 Prometheus 时需要开启；默认由业务按需决定。
        enabled: true
  tracing:
    # 是否启用 tracing 由业务场景决定；开启后继续复用 Boot 标准配置。
    enabled: true
```

说明：

- `quick.observability.*` 只控制平台级底座自身
- exporter、端点暴露、trace 采样等行为继续复用 Spring Boot 标准 `management.*` 配置

## 5. 对外暴露的公共能力

平台层当前公开的主要接口包括：

- `QuickObservabilityTagCustomizer`
  - 让领域模块补充自己的低基数 / 高基数标签
- `QuickObservationConventions`
  - 统一 observation 名称和 tag 键约定
- `QuickMdcKeys`
  - 统一 `traceId / spanId` 等通用日志键
- `QuickMdcSupport`
  - 提供受控的 MDC 作用域写入能力

这些能力都是为了让领域模块以统一方式落 observation、metrics 和日志关联，而不是各写各的。

## 6. 与领域模块的边界

以 reliable-message 为例：

- 平台层：
  - 只负责基础观测设施和命名约束
- 领域层：
  - `quick-start-boot-reliable-message-observability`
  - 负责发送、消费、补偿、死信、运行态等领域指标

后续 MQTT / Cache / Netty 也应该遵循同一模式：

- 平台级公共底座统一复用
- 各自领域指标放在自己的 observability 模块

## 7. 与完整可视化方案的关系

当前平台层默认走标准路线：

- Metrics：Prometheus
- Traces：OTLP -> OTel Collector -> Tempo
- Logs：应用日志文件 + Alloy -> Loki
- UI：Grafana

平台外监控与告警推荐继续由 HertzBeat 负责。

也就是说：

- `quick-start-boot-observability` 只负责让应用“能被观测”
- Grafana / HertzBeat 负责把这些数据真正“看出来”
