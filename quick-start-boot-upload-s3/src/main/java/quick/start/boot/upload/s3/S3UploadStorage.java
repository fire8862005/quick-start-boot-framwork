package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import quick.start.boot.core.upload.UploadHashes;
import quick.start.boot.core.upload.UploadStorage;
import quick.start.boot.core.upload.UploadedFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.ChecksumAlgorithm;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;

/** 已校验文件通过 S3 multipart 发布；生命周期及 S3Client 关闭由应用管理。 */
final class S3UploadStorage implements UploadStorage {

    private static final String HASH_METADATA = "sha256";

    private static final String CONTENT_TYPE = "application/octet-stream";

    private static final int MAX_PARTS = 10_000;

    private static final long MAX_OBJECT_SIZE = 5L * 1024 * 1024 * 1024 * 1024;

    private final S3Client client;

    private final S3UploadOptions options;

    S3UploadStorage(S3Client client, S3UploadOptions options) {
        this.client = Objects.requireNonNull(client, "client");
        this.options = Objects.requireNonNull(options, "options");
    }

    @Override
    public Optional<UploadedFile> find(String key, long size, String hash) throws IOException {
        String objectKey = objectKey(key);
        try {
            var head = client.headObject(HeadObjectRequest.builder().bucket(options.bucket()).key(objectKey).build());
            if (head.contentLength() == null || head.contentLength() != size
                    || !hash.equals(head.metadata().get(HASH_METADATA))) {
                throw new IOException("S3 object size or SHA-256 metadata mismatch");
            }
            return Optional.of(result(objectKey, size, hash));
        }
        catch (S3Exception ex) {
            // 只有明确的不存在可以触发新上传；权限、限流和网络错误不能按秒传未命中处理。
            if (ex.statusCode() == 404
                    && (ex.awsErrorDetails() == null || !"NoSuchBucket".equals(ex.awsErrorDetails().errorCode()))) {
                return Optional.empty();
            }
            throw new IOException("S3 lookup failed", ex);
        }
        catch (SdkException ex) {
            throw new IOException("S3 lookup failed", ex);
        }
    }

    @Override
    public UploadedFile store(String key, Path file, long size, String hash) throws IOException {
        String objectKey = objectKey(key);
        if (Files.size(file) != size || size < 0 || size > MAX_OBJECT_SIZE || hash == null
                || !hash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid verified file metadata");
        }
        long count = size == 0 ? 0 : 1 + (size - 1) / options.partSize();
        if (count > MAX_PARTS) {
            throw new IllegalArgumentException("S3 upload exceeds 10000 parts; increase partSize");
        }
        UploadedFile storedFile = result(objectKey, size, hash);
        String uploadId = null;
        try {
            if (size == 0) {
                client.putObject(PutObjectRequest.builder()
                    .bucket(options.bucket())
                    .key(objectKey)
                    .metadata(Map.of(HASH_METADATA, hash))
                    .contentType(CONTENT_TYPE)
                    .serverSideEncryption(options.encryption())
                    .ssekmsKeyId(options.kmsKeyId())
                    .checksumSHA256(base64(hash))
                    .build(), RequestBody.empty());
                return storedFile;
            }
            uploadId = client
                .createMultipartUpload(CreateMultipartUploadRequest.builder()
                    .bucket(options.bucket())
                    .key(objectKey)
                    .metadata(Map.of(HASH_METADATA, hash))
                    .contentType(CONTENT_TYPE)
                    .checksumAlgorithm(ChecksumAlgorithm.SHA256)
                    .serverSideEncryption(options.encryption())
                    .ssekmsKeyId(options.kmsKeyId())
                    .build())
                .uploadId();
            if (uploadId == null || uploadId.isBlank()) {
                throw new IOException("S3 returned no multipart upload ID");
            }
            var parts = new ArrayList<CompletedPart>();
            for (int number = 1; number <= count; number++) {
                long offset = (number - 1L) * options.partSize();
                long length = Math.min(options.partSize(), size - offset);
                String checksum;
                try (var input = FileRange.open(file, offset, length)) {
                    checksum = base64(UploadHashes.sha256(input));
                }
                var response = client.uploadPart(
                        UploadPartRequest.builder()
                            .bucket(options.bucket())
                            .key(objectKey)
                            .uploadId(uploadId)
                            .partNumber(number)
                            .contentLength(length)
                            .checksumSHA256(checksum)
                            .build(),
                        RequestBody.fromContentProvider(() -> FileRange.open(file, offset, length), length,
                                CONTENT_TYPE));
                parts.add(CompletedPart.builder()
                    .partNumber(number)
                    .eTag(response.eTag())
                    .checksumSHA256(checksum)
                    .build());
            }
            client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(options.bucket())
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
                .build());
            return storedFile;
        }
        catch (IOException | RuntimeException ex) {
            if (uploadId != null) {
                try {
                    client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                        .bucket(options.bucket())
                        .key(objectKey)
                        .uploadId(uploadId)
                        .build());
                }
                catch (RuntimeException abortFailure) {
                    ex.addSuppressed(abortFailure);
                }
            }
            throw new IOException("S3 upload failed; local chunks retained for retry", ex);
        }
    }

    private String objectKey(String key) {
        if (key == null || !key.matches("[0-9a-f]{64}/[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        String result = (options.keyPrefix().isEmpty() ? "" : options.keyPrefix() + "/") + key;
        if (result.getBytes(StandardCharsets.UTF_8).length > 1024) {
            throw new IllegalArgumentException("S3 object key exceeds 1024 bytes");
        }
        return result;
    }

    private UploadedFile result(String key, long size, String hash) throws IOException {
        try {
            return new UploadedFile(new URI("s3", options.bucket(), "/" + key, null), size, hash);
        }
        catch (URISyntaxException ex) {
            throw new IOException("Invalid S3 location", ex);
        }
    }

    private static String base64(String hex) {
        return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hex));
    }

}
