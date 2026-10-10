package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 对象存储直传入口；scope 必须来自可信鉴权上下文，分段从 1 编号。 */
public interface S3DirectUploadOperations {

    Status init(String scope, Request request) throws IOException;

    Status status(String scope, String uploadId) throws IOException;

    /** sha256 为当前分段的 64 位十六进制 SHA-256，绑定到本次上传授权；客户端须携带签名请求头。 */
    PartUrl presignPart(String scope, String uploadId, int partNumber, String sha256) throws IOException;

    /** 服务端通过 ListParts 确认实际分段，不接受客户端声明的 ETag 或完成清单。 */
    Result complete(String scope, String uploadId) throws IOException;

    void abort(String scope, String uploadId) throws IOException;

    int cleanExpired(String scope) throws IOException;

    record Request(String fileName, long fileSize) {
    }

    record Part(int partNumber, long size, String eTag, String checksumSha256) {
    }

    record Status(String uploadId, long fileSize, long partSize, int totalParts, List<Part> uploadedParts,
            Result completedFile) {
        public Status {
            uploadedParts = List.copyOf(uploadedParts);
        }
    }

    record PartUrl(URI url, Map<String, List<String>> headers, long size, Instant expiresAt) {
        public PartUrl {
            headers = headers.entrySet()
                .stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        e -> List.copyOf(e.getValue())));
        }
    }

    /** 直传不返回完整文件 SHA-256；分段 SHA-256 由对象存储验证，location 不代表下载授权。 */
    record Result(URI location, long fileSize) {
    }

}
