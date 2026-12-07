---
title: 场景六：编译期 Codegen 与可观测底座接入
linkTitle: Codegen 与可观测接入
description: 正确配置编译期注解处理器（MapStruct / EntityRef / Protobuf）以及平台级 OTel / Prometheus / MDC 可观测底座。
weight: 60
icon: fa-solid fa-chart-line
tags: [快速开始, codegen, observability, Prometheus, Tempo, Loki]
categories: [场景快速开始]
---

这两个模块分别代表仓库的**编译期提效能力**与**运行期可观测基座**。

## Part A：启用编译期代码生成（Codegen） {#codegen}

1. ### 区分普通依赖与注解处理器路径

   将 `quick-start-boot-codegen-annotations` 放在 `<dependencies>`，将 `quick-start-boot-codegen-processor` **仅放在** `maven-compiler-plugin` 的 `<annotationProcessorPaths>` 中（使用 `@AutoConvert` / `@DeepCloneConvert` 时还需显式引入 `org.mapstruct:mapstruct`）：

   ```xml {title="pom.xml"}
   <dependencies>
       <dependency>
           <groupId>org.dw</groupId>
           <artifactId>quick-start-boot-codegen-annotations</artifactId>
       </dependency>
       <!-- 使用 @AutoConvert 或 @DeepCloneConvert 时按需添加 -->
       <dependency>
           <groupId>org.mapstruct</groupId>
           <artifactId>mapstruct</artifactId>
       </dependency>
   </dependencies>

   <build>
       <plugins>
           <plugin>
               <groupId>org.apache.maven.plugins</groupId>
               <artifactId>maven-compiler-plugin</artifactId>
               <configuration>
                   <annotationProcessorPaths>
                       <path>
                           <groupId>org.dw</groupId>
                           <artifactId>quick-start-boot-codegen-processor</artifactId>
                           <version>${quick-start-boot-codegen-processor.version}</version>
                       </path>
                   </annotationProcessorPaths>
               </configuration>
           </plugin>
       </plugins>
   </build>
   ```

1. ### 创建标记类触发生成

   ```java {title="CodegenMarker.java"}
   import org.dw.quickstart.boot.codegen.annotation.AutoConvert;
   import org.dw.quickstart.boot.codegen.annotation.DeepCloneConvert;
   import org.dw.quickstart.boot.codegen.annotation.EntityRef;
   import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

   @AutoConvert(source = UserDto.class, target = UserDo.class)
   @DeepCloneConvert(UserDto.class)
   @EntityRef(User.class)
   @GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)
   final class CodegenMarker {
   }
   ```

   执行 `mvn compile` 后，即可直接引用 `<source package>.generated.*` 下生成的强类型 Mapper、Ref 与 PayloadExtractor。
{.steps}

---

## Part B：接入平台级可观测底座 {#observability}

### 1. 引入平台底座 Starter（按需叠加领域观测 Starter）

```xml {title="pom.xml"}
<dependencies>
    <!-- 平台级底座：统一 MeterRegistry / ObservationRegistry / MDC -->
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-observability-starter</artifactId>
    </dependency>
    <!-- 可选：若使用可靠消息，叠加对应领域观测 Starter -->
    <dependency>
        <groupId>org.dw</groupId>
        <artifactId>quick-start-boot-reliable-message-observability-starter</artifactId>
    </dependency>
</dependencies>
```

### 2. 最小配置

`quick.observability.*` 只控制底座自身与日志 MDC 关联，其余端点与采样继续复用 Spring Boot 标准 `management.*` 配置：

```yaml {title="application.yml"}
quick:
  observability:
    enabled: true
    log-correlation-enabled: true

management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus
  endpoint:
    health:
      show-details: always
  prometheus:
    metrics:
      export:
        enabled: true
  tracing:
    enabled: true
```

### 3. 配套外部可视化路线

| 观测信号 | 仓库推荐接入路线 | 职责边界 |
| --- | --- | --- |
| **Metrics** | Micrometer → `/actuator/prometheus` → Prometheus → Grafana | 平台底座提供注册表，各领域模块按 `QuickObservationConventions` 埋点 |
| **Traces** | OTLP → OTel Collector → Tempo → Grafana | 自动透传上下文并通过 `QuickMdcKeys` 关联 `traceId / spanId` |
| **Logs** | 应用日志文件 + Alloy → Loki → Grafana | 配合 `QuickMdcSupport` 做受控 MDC 作用域写入 |
| **外部拨测与告警** | HertzBeat | 独立于平台底座外部运行，框架不绑定其 SDK |
{.wide}
