package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import quick.start.boot.upload.UploadContentTypes;
import quick.start.boot.upload.StoredFile;

/**
 * 对象存储直传入口；scope 由服务端统一生成，例如 user:7 或固定业务范围 app，禁止客户端任意指定。 与服务端接收共用 scope.allowed 白名单或
 * UploadScopePolicy Bean，分段从 1 编号。
 */
public interface S3DirectUploadOperations {

    Status init(String scope, Request request) throws IOException;

    Status status(String scope, String uploadId) throws IOException;

    /** checksumHex 为任务所选算法的分段十六进制校验值，绑定到上传授权；客户端须携带签名请求头。 */
    PartUrl presignPart(String scope, String uploadId, int partNumber, String checksumHex) throws IOException;

    /** 服务端通过 ListParts 确认实际分段，不接受客户端声明的 ETag 或完成清单。 */
    StoredFile complete(String scope, String uploadId) throws IOException;

    void abort(String scope, String uploadId) throws IOException;

    /** 中止过期 multipart，成功后删除本地临时文件和任务记录；失败保留记录供重试。 */
    int cleanExpired(String scope) throws IOException;

    /** 后台管理入口：发现全部范围的过期任务，不依赖当前用户或范围授权；不向普通上传用户开放。 */
    int cleanExpired() throws IOException;

    record Request(String fileName, long fileSize, String contentType) {
        public Request(String fileName, long fileSize) {
            this(fileName, fileSize, UploadContentTypes.DEFAULT);
        }

        public Request {
            contentType = UploadContentTypes.normalize(contentType);
        }
    }

    record Part(int partNumber, long size, String eTag, String checksum, S3ChecksumAlgorithm checksumAlgorithm) {
        public Part(int partNumber, long size, String eTag, String checksumSha256) {
            this(partNumber, size, eTag, checksumSha256, S3ChecksumAlgorithm.SHA256);
        }

        /** 兼容原 SHA-256 调用方；其他算法请读取 checksum。 */
        public String checksumSha256() {
            return checksumAlgorithm == S3ChecksumAlgorithm.SHA256 ? checksum : null;
        }
    }

    record Status(String uploadId, long fileSize, long partSize, int totalParts, List<Part> uploadedParts,
            StoredFile completedFile, S3ChecksumAlgorithm checksumAlgorithm, String contentType) {
        public Status(String uploadId, long fileSize, long partSize, int totalParts, List<Part> uploadedParts,
                StoredFile completedFile) {
            this(uploadId, fileSize, partSize, totalParts, uploadedParts, completedFile, S3ChecksumAlgorithm.SHA256,
                    UploadContentTypes.DEFAULT);
        }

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

}
