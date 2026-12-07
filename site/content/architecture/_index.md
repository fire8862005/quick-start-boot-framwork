---
title: 系统架构
linkTitle: 系统架构
description: 从整体视角把握 quick-start-boot-framwork 的五层模块架构、17 个顶层组件分布与依赖治理原则。
weight: 10
icon: fa-solid fa-sitemap
page_width: wide
cascade:
  type: docs
tags: [架构, 模块治理, Maven]
categories: [系统架构]
---

`quick-start-boot-framwork` 是一个基于 **Maven 多模块**、**Spring Boot 3** 与 **JDK 17** 的企业级快速启动框架仓库。它不追求把所有技术塞进一个“大而全的公共包”，而是坚持**按职责分层、按场景选配 Starter、显式开启基础设施**的设计原则。

> [!NOTE] 项目官方参考资料
> 本站点（`site/`）是 `quick-start-boot-framwork` 的唯一文档与约束参考资料源。按 {{< kbd "Ctrl" "K" >}}（macOS {{< kbd "Cmd" "K" >}}）可全局离线检索任意模块、配置项与约束；详细依赖与格式红线见[项目约束与工程规范](/architecture/dependency-governance/)。

## 交互式能力全景导图 {#capability-mindmap}

点击节点圆点可展开或收起分支，滚轮缩放，拖拽画布平移。所有节点均对应当前仓库中真实存在的模块：

```markmap
---
markmap:
  foldLevel: 2
  colorDepth: 2
---

# quick-start-boot-framwork
## 1. 统一核心契约与序列化
- `quick-start-boot-core` — ErrorCode、BusinessException、AOP、分布式锁、工具集
- `quick-start-boot-web` — ApiResponse、GlobalWebExceptionHandler（显式开启）
- `quick-start-boot-json` — 统一 Jackson ObjectMapper 与 JsonOperations
- `quick-start-boot-masking` — 类型安全 @Mask 脱敏与 MaskingPolicy SPI
## 2. 请求治理与多级缓存
- `quick-start-boot-ratelimit` — Redis 单键 Lua 固定窗口限流
- `quick-start-boot-idempotent` — 租约防重与 Spring 事务提交后确认
- `quick-start-boot-cache` — 同步 / CompletionStage / Mono 三链隔离 L1+L2 缓存
## 3. 可靠消息与长连接通信
- `quick-start-boot-reliable-message` — Kafka / Pulsar / RabbitMQ / RocketMQ 嵌入式可靠消息
- `quick-start-boot-mqtt` — MQTT 3.1.1 (v3) 与 MQTT 5 (v5) 双栈隔离
- `quick-start-boot-spring-netty` — 静态单协议服务端运行时（5 种内置协议）
## 4. 文件存储与办公数据 I/O
- `quick-start-boot-upload` — 分片上传、断点续传、HTTP Range 下载
- `quick-start-boot-upload-s3` — AWS SDK v2 / MinIO 对象存储与预签名直传
- `quick-start-boot-excel` — 基于 Apache Fesod 的批量导入校验与分批导出
## 5. 工程效能与可观测底座
- `quick-start-boot-codegen-annotations` — SOURCE 级标记注解 API
- `quick-start-boot-codegen-processor` — 编译期 MapStruct / EntityRef / Protobuf 生成器
- `quick-start-boot-observability` — MeterRegistry / ObservationRegistry / MDC 公共底座
- `quick-start-boot-acl` — 权限模块占位（认证鉴权流程暂未实现）
```

## 五层架构总览图 {#layered-architecture}

框架将 17 个顶层模块收口为五个逻辑层次。每个子模块均可按需独立引入，**严禁核心层反向依赖 Web 容器或特定传输协议**。点击下方总架构图可全屏缩放；点击[单模块架构](/architecture/modules/)或下方对应模块入口即可查看**每个模块的专属单一架构图与完整参考文档**。

![quick-start-boot-framwork 五层系统总架构图](/images/arch/arch-system-overview.svg)
{width="1240" height="760" caption="quick-start-boot-framwork 五层系统总架构（点击图片全屏放大）"}

> [!NOTE] 为什么 `upload`、`excel`、`mqtt` 不强制绑定 `core`？
> `quick-start-boot-upload` 和 `quick-start-boot-excel` 被刻意设计为**可独立引入的通用组件**，即使外部 Spring Boot 应用不采用仓库的 `core` 体系，也能直接依赖并自动装配使用。

## 聚合模块规模分布 {#module-scale}

仓库同时包含单模块组件（如 `core`、`web`、`excel`）和采用“内部短目录、对外完整 `artifactId`”的多子模块聚合家族。下图展示当前仓库各模块族的子模块构成：

```echarts {height="340px"}
tooltip:
  trigger: axis
  axisPointer:
    type: shadow
grid:
  left: 168
  right: 36
  top: 24
  bottom: 32
xAxis:
  type: value
  name: 子模块数
yAxis:
  type: category
  inverse: true
  data:
    - reliable-message 聚合族
    - cache 聚合族
    - spring-netty 聚合族
    - masking 聚合族
    - mqtt 双栈聚合族
    - json 聚合族
    - observability 聚合族
    - 独立单模块组件（合计）
series:
  - name: 模块数
    type: bar
    barMaxWidth: 24
    label:
      show: true
      position: right
    data: [29, 13, 8, 5, 5, 4, 3, 10]
```

## 仓库物理目录结构 {#repo-layout}

```filetree {title="quick-start-boot-framwork/" wrap=true}
- quick-start-boot-framwork/
  - pom.xml                              # 根聚合 POM，继承 boot-parent，统一管理 revision 与子模块版本
  - .springjavaformatconfig              # Spring Java Format 11 基线与 4 空格缩进配置
  - .githooks/                           # 项目级 pre-commit hook，仅格式化暂存区 Java 变更
  - quick-start-boot-core/               # 非 Web 通用基础内核：ErrorCode、异常、AOP、锁与工具类
  - quick-start-boot-web/                # Spring MVC 统一异常处理与 ApiResponse 协议
  - quick-start-boot-json/               # 聚合目录（api / core / autoconfigure / starter）
  - quick-start-boot-masking/            # 聚合目录（api / core / jackson / autoconfigure / starter）
  - quick-start-boot-ratelimit/          # Redis 单键 Lua 固定窗口限流
  - quick-start-boot-idempotent/         # Redis 执行租约 + Spring 事务同步幂等
  - quick-start-boot-cache/              # 同步 / 异步 / 响应式多级缓存聚合族
  - quick-start-boot-reliable-message/   # Kafka / Pulsar / RabbitMQ / RocketMQ 嵌入式可靠消息族
  - quick-start-boot-mqtt/               # MQTT v3 / v5 双栈隔离通信模块
  - quick-start-boot-spring-netty/       # 静态单协议 Netty 服务端运行时与压测/样例
  - quick-start-boot-upload/             # 分片上传、断点续传与 Range 下载核心
  - quick-start-boot-upload-s3/          # S3 / MinIO 对象存储与预签名直传扩展
  - quick-start-boot-excel/              # 基于 Apache Fesod 的批量导入校验与分批导出
  - quick-start-boot-codegen-annotations/ # 编译期代码生成 SOURCE 注解 API
  - quick-start-boot-codegen-processor/  # 编译期 Annotation Processor 实现
  - quick-start-boot-observability/      # 平台级 OTel / Micrometer / MDC 可观测底座
  - quick-start-boot-acl/                # 权限模块预留壳（当前尚未实现认证鉴权流程）
  - docker/                              # 本地可观测栈、Postgres、Ollama 等联调编排
  - site/                                # 本 Hugo + OINK 个人知识库站点源码
```

## 继续阅读 {#next}
