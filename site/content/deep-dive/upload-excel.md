---
title: 大文件上传下载与 Fesod Excel 边界
linkTitle: 上传下载与 Excel
description: 对比服务端分片与 S3 直传路径、资源预算与多实例约束，以及 Apache Fesod 批量导入导出的实测容量与容错语义。
weight: 50
icon: fa-solid fa-hard-drive
tags: [upload, s3, download, excel, Fesod]
categories: [重点讲解]
---

大文件传输和批量 Excel 导入导出都直接面对不可信的外部文件流。本页梳理两条核心 I/O 链路的架构取舍、真实本机容量验证数据与生产部署红线。

## 一、大文件上传：服务端分片 vs S3 直传 {#upload-modes}

两条路径可以在同一应用中共存，均返回统一的完成记录 `StoredFile(location, fileName, sha256, metadata)`（直传模式下 `sha256` 为 `null`），不会按文件大小或后缀自动切换。单模块详细架构图请参见 [upload 架构页](/architecture/modules/upload/) 与 [upload-s3 架构页](/architecture/modules/upload-s3/)。

### 多实例部署与运维红线

> [!CAUTION] 当前任务仓基于文件系统，多实例部署必须共享工作目录
> - **服务端分片**与 **S3 直传** 的任务元数据与锁文件分别存放在 `workspace/tasks` 和 `workspace/direct-tasks`。多副本部署时，各实例**必须挂载同一个支持文件锁与原子移动的共享目录**，否则负载均衡打到另一实例无法接续任务。
> - **S3 直传必须配置 Bucket Lifecycle**：防止“远端 Multipart 已创建、本地记录落盘前进程崩溃”导致孤儿分段长期计费（例如配置 `AbortIncompleteMultipartUpload: DaysAfterInitiation = 1`）。
> - **过期清理调度**：配置 `quick.start.boot.upload.cleanup.enabled=true` 后自动扫描所有 scope 回收过期任务，无需维护用户白名单。

### HTTP Range 断点续传与版本锁

- `DownloadOperations` 完整实现 HTTP 条件请求与 Range 续传（`200 / 206 / 304 / 412 / 416`）。客户端恢复下载时携带 `Range` 与 `If-Range: "<ETag>"`：ETag 匹配返回 `206`，文件变更返回 `200` 要求重下。
- `S3DownloadOperations` 签发预签名下载 URL，自动绑定文件名、`Content-Type`、`If-Match` 及（开启版本控制时的）固定 `versionId`；对象被覆盖时旧授权直接返回 `412`，防止拼出损坏文件。

## 二、Excel 批量处理：稳定内核 + Fesod 原生逃生舱 {#excel-design}

`quick-start-boot-excel` 底座采用 `org.apache.fesod:fesod-sheet:2.1.0-incubating`，内置 Jakarta Validation 实现。单模块架构图请参见 [excel 架构页](/architecture/modules/excel/)。

### 容错策略与错误模型

| 异常/错误阶段 | 归类标记 | `CONTINUE`（默认）行为 | `FAIL_FAST` 行为 |
| --- | --- | --- | --- |
| 单元格类型转换失败 | `CONVERSION` | 记录安全提示（不回传原始单元格值），跳过该行继续 | 记录首个错误行后立即抛 `ExcelImportException(ROW_ERROR)` |
| Jakarta Validation 字段约束失败 | `VALIDATION` | 同上，不进入业务行校验 | 同上（保留该行全部约束错误后中止） |
| `ExcelRowValidator` 业务校验失败 | `BUSINESS` | 记录错误，跳过该行继续 | 同上 |
| 损坏 XLSX / 表头不符 / 缺 Sheet | `FORMAT` | 立即中止抛出 `ExcelImportException` | 立即中止抛出 `ExcelImportException` |
| 超出 `max-file-size` 或 `max-import-rows` | `LIMIT` | **不忽略**，立即中止（附已扫描快照 `result()`） | 立即中止 |
| 输入流 I/O、校验器或批次回调异常 | `PROCESSING` | 立即中止，绝不伪装为可跳过行错误 | 立即中止 |
{.wide}

### 仓库实测本机容量基线（参考数据）

> [!NOTE] 测试口径说明
> 以下数据来自仓库 `README.md` 记录的 2026-11-07 本机容量验证（Windows / Ryzen 7 8845H / JDK 17 / `-Xmx512m` / 8 列 DTO / 500 行分批、回调仅计数不写库），仅反映组件自身流式解析开销，**不构成生产吞吐或并发承诺**。

```echarts {height="320px"}
tooltip:
  trigger: axis
  axisPointer:
    type: shadow
legend:
  data: [耗时 (秒), 采样已用堆峰值 (MiB)]
grid:
  left: 64
  right: 64
  top: 48
  bottom: 48
xAxis:
  type: category
  data:
    - "10万行双Sheet导入"
    - "100001行触发LIMIT"
    - "10万行含1%错误"
    - "百万行流式导出"
yAxis:
  - type: value
    name: 耗时 (秒)
  - type: value
    name: 堆峰值 (MiB)
series:
  - name: 耗时 (秒)
    type: bar
    barMaxWidth: 26
    data: [1.68, 1.67, 1.68, 19.88]
  - name: 采样已用堆峰值 (MiB)
    type: line
    yAxisIndex: 1
    data: [305, 301, 234, 309]
```

### Excel 工程保护默认参数 {#excel-config}

| 属性（`quick.start.boot.excel.*`） | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `enabled` | boolean | `true` | 自动装配无状态 `ExcelOperations` Bean |
| `batch-size` | integer | `500` | 导入每批交付最大行数与导出分页请求条数 |
| `max-file-size` | DataSize | `20MB` | 单次导入允许消费的输入流最大字节数（需与 `spring.servlet.multipart` 协调） |
| `max-import-rows` | integer | `100000` | 工作簿合计非空导入行上限（多 Sheet 共享计数） |
| `max-errors` | integer | `1000` | 内存中最多保留的 `ExcelError` 明细条数（截断后仍继续准确统计 `errorCount`） |
| `max-export-rows` | integer | `1000000` | 单次导出总行数保护上限 |
| `rows-per-sheet` | integer | `1000000` | 单 Sheet 上限（1～1000000），超限自动续建新 Sheet |
{.fields meta="type default"}
