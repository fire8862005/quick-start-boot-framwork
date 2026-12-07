---
title: quick-start-boot-upload-s3
linkTitle: upload-s3（对象存储与直传）
description: 基于 AWS SDK for Java v2 的 S3 / MinIO 存储扩展、预签名分片直传与固定版本预签名下载。
weight: 120
icon: fa-solid fa-bucket
tags: [upload-s3, S3, MinIO, 预签名, 直传]
categories: [单模块架构]
---

`quick-start-boot-upload-s3` 扩展自 `quick-start-boot-upload`，引入 AWS SDK for Java v2，使同一套 `UploadOperations` / `DownloadOperations` 无缝切换至对象存储，同时额外提供 `S3DirectUploadOperations`（客户端直传）与 `S3DownloadOperations`（预签名直连下载）。

![quick-start-boot-upload-s3 架构图](/images/arch/arch-upload-s3.svg)
{width="1200" height="640" caption="quick-start-boot-upload-s3 对象存储与预签名直传架构（点击图片可全屏放大）"}

## Maven 坐标与 S3 常用属性 {#config}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-upload-s3</artifactId>
</dependency>
```

| 属性（`quick.start.boot.upload.s3.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `bucket` / `region` | string | 必填 | 目标桶须已存在，组件不自动建桶 |
| `endpoint` / `path-style` | string / boolean | 默认 / `false` | 对接 MinIO 等兼容存储时填 endpoint 并设 `path-style: true` |
| `access-key` / `secret-key` | string | 默认凭据链 | 必须成对配置；省略时走 AWS 默认凭据链 / 工作负载身份 |
| `key-prefix` / `part-size` | string / DataSize | `uploads` / `8MB` | 对象前缀与向 S3 发送的分段大小（5MiB～5GiB） |
| `checksum-algorithm` | enum | `SHA256` | 直传分段完整性校验算法 |
| `direct.enabled` / `direct.signature-duration` | boolean / duration | `false` / `15m` | 开启 S3 预签名分片直传与签名有效期（1s～7d） |
{.fields meta="type default"}

> [!CAUTION] 生产上线必配清单
> 1. **Bucket Lifecycle**：必须配置 `AbortIncompleteMultipartUpload`，兜底清理建任务后进程中断遗留的远端孤儿分段。
> 2. **Bucket CORS**：直传需放行前端源、`PUT` 与 `x-amz-checksum-*`；直下需放行 `GET/HEAD`、`Range`、`If-Match` 并暴露 `ETag` / `Content-Range` / `Content-Disposition`。

**深入阅读**：[上传下载与 Excel 深度解析](/deep-dive/upload-excel/) · [大文件与 Excel 快速开始](/quickstart/file-and-excel/)
