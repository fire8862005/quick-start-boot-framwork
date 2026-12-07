---
title: 场景三：大文件上传下载与 Excel 批量处理
linkTitle: 文件上传下载与 Excel
description: 快速接入分片秒传、S3 直传、HTTP Range 断点续传，以及基于 Apache Fesod 的批量表格校验导入与分批导出。
weight: 30
icon: fa-solid fa-file-arrow-up
tags: [快速开始, upload, s3, download, excel]
categories: [场景快速开始]
---

这两个模块均不强依赖 `quick-start-boot-core`，可以直接引入任意 Spring Boot 3 应用。

## Part A：大文件分片上传与 Range 下载 {#upload-download}

### 1. 选择存储后端依赖与配置

```xml {tab="本地文件系统存储" group="storage-backend" value="file"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-upload</artifactId>
</dependency>
```

```xml {tab="AWS S3 / MinIO 对象存储（含直传与预签名）" value="s3"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-upload-s3</artifactId>
</dependency>
```

对应的 `application.yml` 配置：

```yaml {tab="本地文件系统配置" group="storage-backend" value="file"}
quick:
  start:
    boot:
      upload:
        enabled: true
        storage: file
        workspace: ./runtime/uploads
        cleanup:
          enabled: true
          interval: 1h
      download:
        enabled: true
```

```yaml {tab="S3 / MinIO 配置（支持直传）" value="s3"}
quick:
  start:
    boot:
      upload:
        enabled: true
        storage: s3
        workspace: ./runtime/uploads-s3
        cleanup:
          enabled: true
          interval: 1h
        s3:
          bucket: ${S3_BUCKET}
          endpoint: ${S3_ENDPOINT}
          region: ${S3_REGION:us-east-1}
          path-style: true
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          direct:
            enabled: true
            signature-duration: 15m
      download:
        enabled: true
        signature-duration: 15m
```

### 2. 分片上传与 Range 断点下载 Service

业务代码通过 `UploadOperations` 和 `DownloadOperations` 屏蔽底层本地文件与 S3 差异：

```java {title="AttachmentService.java" collapse=35}
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import quick.start.boot.upload.DownloadOperations;
import quick.start.boot.upload.DownloadRequest;
import quick.start.boot.upload.StoredFile;
import quick.start.boot.upload.UploadHashes;
import quick.start.boot.upload.UploadOperations;
import quick.start.boot.upload.UploadRequest;

@Service
public class AttachmentService {
    private final UploadOperations uploads;
    private final DownloadOperations downloads;

    public AttachmentService(UploadOperations uploads, DownloadOperations downloads) {
        this.uploads = uploads;
        this.downloads = downloads;
    }

    public StoredFile uploadExample(String currentUserId) throws IOException {
        String scope = "user:" + currentUserId; // 必须由服务端可信登录态生成
        byte[] content = "分片上传示例".getBytes(StandardCharsets.UTF_8);
        String hash = UploadHashes.sha256(new ByteArrayInputStream(content));

        var task = uploads.init(scope, new UploadRequest("示例.txt", content.length, hash, 8, "text/plain"));
        if (!task.completed()) {
            for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
                if (task.uploadedChunks().contains(i)) {
                    continue;
                }
                int offset = Math.toIntExact((i - UploadOperations.FIRST_CHUNK_NUMBER) * task.chunkSize());
                byte[] chunk = Arrays.copyOfRange(content, offset,
                        Math.min(content.length, Math.toIntExact(offset + task.chunkSize())));
                try (var input = new ByteArrayInputStream(chunk)) {
                    uploads.uploadChunk(scope, task.uploadId(), i, input, null);
                }
            }
        }
        return uploads.complete(scope, task.uploadId());
    }

    public ResponseEntity<StreamingResponseBody> download(
            StoredFile authorizedFile, HttpMethod method, HttpHeaders requestHeaders) throws IOException {
        var result = downloads.prepare(new DownloadRequest(authorizedFile), method, requestHeaders);
        return ResponseEntity.status(result.statusCode())
                .headers(result.headers())
                .body(result::writeTo);
    }
}
```

> [!TIP] 无需搭建 S3 即可先运行本地模块测试
> ```bash
> mvn -pl quick-start-boot-upload -am test
> ```

---

## Part B：Excel 批量校验导入与流式导出 {#excel}

1. ### 引入依赖（自动装配 `ExcelOperations` 与内置 Jakarta Validation）

   ```xml {title="pom.xml"}
   <dependency>
       <groupId>org.dw</groupId>
       <artifactId>quick-start-boot-excel</artifactId>
   </dependency>
   ```

1. ### 定义导入导出白名单 DTO 与 HTTP 闭环接口

   ```java {title="ExcelExampleController.java" collapse=35}
   import jakarta.validation.constraints.Min;
   import jakarta.validation.constraints.NotBlank;
   import java.io.IOException;
   import java.util.List;
   import java.util.concurrent.atomic.AtomicLong;
   import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
   import org.apache.fesod.sheet.annotation.ExcelProperty;
   import org.springframework.http.ResponseEntity;
   import org.springframework.web.bind.annotation.GetMapping;
   import org.springframework.web.bind.annotation.PostMapping;
   import org.springframework.web.bind.annotation.RequestParam;
   import org.springframework.web.bind.annotation.RestController;
   import org.springframework.web.multipart.MultipartFile;
   import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
   import quick.start.boot.excel.ExcelDownload;
   import quick.start.boot.excel.ExcelImportResult;
   import quick.start.boot.excel.ExcelOperations;

   @RestController
   public class ExcelExampleController {
       private final ExcelOperations excel;

       public ExcelExampleController(ExcelOperations excel) {
           this.excel = excel;
       }

       @PostMapping("/examples/excel/import")
       public ExcelImportResult importUsers(@RequestParam("file") MultipartFile file) throws IOException {
           AtomicLong accepted = new AtomicLong();
           try (var input = file.getInputStream()) {
               return excel.read(input, UserRow.class, batch -> accepted.addAndGet(batch.size()));
           }
       }

       @GetMapping("/examples/excel/export")
       public ResponseEntity<StreamingResponseBody> exportUsers() {
           List<UserRow> rows = List.of(new UserRow("张三", 20));
           return ResponseEntity.ok()
                   .headers(ExcelDownload.headers("用户清单"))
                   .body(output -> excel.write(output, UserRow.class, "用户", rows));
       }

       @ExcelIgnoreUnannotated
       public static class UserRow {
           @ExcelProperty("姓名")
           @NotBlank(message = "姓名不能为空")
           private String name;

           @ExcelProperty("年龄")
           @Min(value = 0, message = "年龄不能小于零")
           private Integer age;

           public UserRow() {}
           public UserRow(String name, Integer age) { this.name = name; this.age = age; }
           public String getName() { return name; }
           public void setName(String name) { this.name = name; }
           public Integer getAge() { return age; }
           public void setAge(Integer age) { this.age = age; }
       }
   }
   ```

1. ### 验证闭环与进阶用法

   启动后先 `GET /examples/excel/export` 下载文件，再作为 `file` 字段 `POST /examples/excel/import` 即可跑通。
   - **遇错即停**：使用 `ExcelImport.of(UserRow.class).rowErrorPolicy(ExcelRowErrorPolicy.FAIL_FAST)`。
   - **分页大导出**：`excel.write(output, UserRow.class, "用户", (page, size) -> userService.findExportPage(page, size))`（页码从 `0` 开始，返回空列表结束）。
   - **复杂模板填充**：直接 `import org.apache.fesod.sheet.FesodSheet`，无需额外引入 Fesod 依赖。
{.steps}
