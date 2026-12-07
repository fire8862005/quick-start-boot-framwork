---
title: 场景快速开始
linkTitle: 场景快速开始
description: 按真实业务场景组织的六大最小可运行指南，不翻源码即可在 5 分钟内完成接入与本地验证。
weight: 40
icon: fa-solid fa-rocket
cascade:
  type: docs
tags: [快速开始, Starter, 最小示例]
categories: [场景快速开始]
---

本栏目所有指南均遵循仓库文档规范：**最小可运行示例 → 示例逐段解释 → 常用配置说明 → 进阶边界**。只要明确当前业务场景，挑对应的一篇直接按步骤操作即可。

## 接入前环境要求 {#prerequisites}

```infographic {height="300px"}
infographic list-row-simple-horizontal-arrow
data
  title 通用接入准备流程
  items
    - label 1. 环境基线
      desc JDK 17 + Maven 3.8+ + Spring Boot 3
    - label 2. 引入 Starter
      desc 继承 boot-parent 托管版本，按场景选配依赖
    - label 3. 显式开启
      desc Web / 限流 / 幂等 / 上传均需显式 enabled=true
    - label 4. 本地验收
      desc 运行受影响模块测试与 mvn verify
```

> [!TIP] 关于依赖版本号
> 当你的项目继承本仓库父 POM（`org.dw:quick-start-boot-framwork` 或 `boot-parent`）时，下述 `<dependency>` 中的 `<version>` 可直接省略；外部独立工程接入时请指定仓库当前发布版本（例如 `1.0.1` 或对应模块版本）。

## 选择你的业务场景 {#scenarios}
