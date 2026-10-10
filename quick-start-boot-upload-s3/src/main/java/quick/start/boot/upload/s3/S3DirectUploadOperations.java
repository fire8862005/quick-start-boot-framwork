package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import quick.start.boot.core.upload.UploadContentTypes;

/** 对象存储直传入口；scope 必须来自可信鉴权上下文，分段从 1 编号。 */
public interface S3DirectUploadOperations {

    Status init(String scope, Request request) throws IOException;

    Status status(String scope, String uploadId) throws IOException;

    /** checksumHex 为任务所选算法的分段十六进制校验值，绑定到上传授权；客户端须携带签名请求头。 */
    PartUrl presignPart(String scope, String uploadId, int partNumber, String checksumHex) throws IOException;

    /** 服务端通过 ListParts 确认实际分段，不接受客户端声明的 ETag 或完成清单。 */
    Result complete(String scope, String uploadId) throws IOException;

    void abort(String scope, String uploadId) throws IOException;

    int cleanExpired(String scope) throws IOException;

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
            Result completedFile, S3ChecksumAlgorithm checksumAlgorithm, String contentType) {
        public Status(String uploadId, long fileSize, long partSize, int totalParts, List<Part> uploadedParts,
                Result completedFile) {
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

    /** 直传不返回完整文件 SHA-256；所选分段 checksum 由对象存储验证，location 不代表下载授权。 */
    record Result(URI location, long fileSize) {
    }

}
