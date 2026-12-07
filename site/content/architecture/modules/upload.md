---
title: quick-start-boot-upload
linkTitle: upload（分片上传与下载）
description: 脱离 core 独立可用的大文件分片上传、SHA-256 秒传、资源预算保护与 HTTP Range 条件下载组件。
weight: 110
icon: fa-solid fa-cloud-arrow-up
tags: [upload, download, Range, 秒传, 断点续传]
categories: [单模块架构]
---

`quick-start-boot-upload` 提供统一的服务端分片上传（`UploadOperations`）与 HTTP Range 条件下载（`DownloadOperations`）能力，不依赖 `quick-start-boot-core`，可独立嵌入任何 Spring Boot 3 应用。

![quick-start-boot-upload 架构图](/images/arch/arch-upload.svg)
{width="1200" height="650" caption="quick-start-boot-upload 分片上传与 Range 下载架构（点击图片可全屏放大）"}

## Maven 坐标与核心保护参数 {#config}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-upload</artifactId>
</dependency>
```

| 属性（`quick.start.boot.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `upload.enabled` / `download.enabled` | boolean | `false` / `false` | 分别显式开启上传与下载基础设施 |
| `upload.storage` | enum | `file` | `file` 或 `s3`（未装后端时启动失败，不静默回退） |
| `upload.workspace` | path | `./runtime/uploads` | 服务独占目录，多实例部署须共享支持文件锁与原子移动的存储 |
| `upload.max-file-size` / `max-chunk-size` | DataSize | `20GB` / `8MB` | 单文件与单片上限 |
| `upload.resources.max-active-tasks-per-scope` | integer | `4` | 每个可信 scope 未完成任务数上限 |
| `upload.resources.max-staging-size` | DataSize | `40GB` | 全局共享暂存预算（按 `2 × fileSize` 预留） |
| `upload.resources.max-concurrent-publishes` | integer | `2` | 同时合并发布的并发槽位 |
| `upload.cleanup.enabled` / `interval` | boolean / duration | `false` / `1h` | 自动扫描全部 scope 回收过期任务与残留暂存 |
{.fields meta="type default"}

## 本地验收与深入阅读 {#links}

```bash {title="免外部存储运行上传下载单元测试"}
mvn -pl quick-start-boot-upload -am test
```

**深入阅读**：[上传下载与 Excel 深度解析](/deep-dive/upload-excel/) · [大文件与 Excel 快速开始](/quickstart/file-and-excel/)
