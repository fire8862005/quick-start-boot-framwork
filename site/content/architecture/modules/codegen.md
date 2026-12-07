---
title: quick-start-boot-codegen-*
linkTitle: codegen（编译期生成）
description: 注解 API 与编译期 APT 处理器严格隔离的代码生成套件：自动生成 MapStruct Mapper、DeepClone、EntityRef 与 Protobuf 提取器。
weight: 140
icon: fa-solid fa-microchip
tags: [codegen, APT, MapStruct, Protobuf]
categories: [单模块架构]
---

仓库编译期代码生成严格拆分为 `quick-start-boot-codegen-annotations`（仅 SOURCE 注解）与 `quick-start-boot-codegen-processor`（仅配置在编译器 `annotationProcessorPaths`），绝不进入 `core` 或父 POM 全局链路。

![quick-start-boot-codegen 架构图](/images/arch/arch-codegen.svg)
{width="1200" height="600" caption="quick-start-boot-codegen 编译期物理隔离架构（点击图片可全屏放大）"}

## 四类注解与生成规则 {#rules}

| 标记注解 | 生成产物路径 | 伴生依赖 |
| --- | --- | --- |
| `@AutoConvert(source, target)` | `<sourcePkg>.generated.<SourceSimpleName>Mapper` | `org.mapstruct:mapstruct` |
| `@DeepCloneConvert(type)` | `<sourcePkg>.generated.<SourceSimpleName>DeepCloneMapper` | `org.mapstruct:mapstruct` |
| `@EntityRef(entity)` | `<entityPkg>.generated.<EntitySimpleName>Ref` | 无 |
| `@GenerateProtobufPayloadExtractor(envelope)` | `<envelopePkg>.generated.<EnvelopeSimpleName>PayloadExtractor` | Protobuf 运行时 |
{.wide}

**深入阅读**：[编译期 Codegen 接入步骤](/quickstart/observability-and-codegen/#codegen) · [仓库依赖分层规范](/architecture/dependency-governance/#rule-codegen)
