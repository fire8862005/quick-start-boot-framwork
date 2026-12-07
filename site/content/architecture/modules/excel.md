---
title: quick-start-boot-excel
linkTitle: excel（Fesod 批量表格）
description: 基于 Apache Fesod 2.1.0 的同步分批导入校验、分页续 Sheet 导出与原生 FesodSheet 逃生舱。
weight: 130
icon: fa-solid fa-file-excel
tags: [excel, Fesod, 导入导出, Jakarta Validation]
categories: [单模块架构]
---

`quick-start-boot-excel` 脱离 `core` 独立可用，默认开箱自动装配无状态 `ExcelOperations` Bean 并内置 Jakarta Validation 实现，坚持“统一校验内核 + 原生 `FesodSheet` 无损逃生舱”双轨架构。

![quick-start-boot-excel 架构图](/images/arch/arch-excel.svg)
{width="1200" height="650" caption="quick-start-boot-excel 批量导入导出双轨架构（点击图片可全屏放大）"}

## Maven 坐标与双轨选型 {#selection}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-excel</artifactId>
</dependency>
```

| 业务需求 | 推荐路径 | 组件是否施加校验与限额 |
| --- | --- | --- |
| 常规 `.xlsx` 导入（单/多 Sheet）、自定义转换、分页导出与样式 | `ExcelOperations.read/write` + `ExcelImport` / `ExcelExport` | **是**（表头、类型、Jakarta 校验、错误统计、20MB/10万行保护） |
| 已有 `.xlsx` 复杂模板填充、插图、动态列、多模型多 Sheet 导出 | 直接 `import org.apache.fesod.sheet.FesodSheet` | **否**（遵循 Fesod 原生流关闭与异常语义） |
{.wide}

**深入阅读**：[上传下载与 Excel 实测容量与参数](/deep-dive/upload-excel/#excel-design) · [大文件与 Excel 快速开始](/quickstart/file-and-excel/#excel)
