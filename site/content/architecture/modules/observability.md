---
title: quick-start-boot-observability
linkTitle: observability（可观测底座）
description: 3 子模块平台级公共可观测底座：统一 MeterRegistry / ObservationRegistry / MDC 键规范与 Grafana 栈集成路线。
weight: 150
icon: fa-solid fa-chart-line
tags: [observability, Prometheus, Tempo, Loki, Grafana, MDC]
categories: [单模块架构]
---

`quick-start-boot-observability` 是全平台的公共可观测性底座，采用 `api`、`autoconfigure`、`starter` 三子模块架构，统一平台观测接法、日志 MDC 键与标签扩展 SPI，避免各领域模块各自重复装配或产生循环依赖。

![quick-start-boot-observability 架构图](/images/arch/arch-observability.svg)
{width="1200" height="620" caption="quick-start-boot-observability 平台级底座与外部栈集成架构（点击图片可全屏放大）"}

## 平台层 vs 领域层的清晰边界 {#boundary}

- **平台层负责**：`MeterRegistry`、`ObservationRegistry` 自动装配，`QuickObservabilityTagCustomizer`、`QuickObservationConventions`、`QuickMdcKeys`（`traceId / spanId`）与受控写入工具 `QuickMdcSupport`。
- **平台层明确不做**：不定义 `reliable-message`、`mqtt`、`cache`、`netty` 的任何领域指标名，不绑定 HertzBeat 等外部监控平台 SDK。
- **推荐可视化栈**：Metrics 走 **Prometheus**、Traces 走 **OTLP → OTel Collector → Tempo**、Logs 走 **Alloy → Loki**，统一在 **Grafana** 查看（本地联调编排见仓库 `docker/observability-stack/`），平台外拨测与告警由 **HertzBeat** 独立承担。

**深入阅读**：[Codegen 与可观测底座快速接入](/quickstart/observability-and-codegen/#observability)
