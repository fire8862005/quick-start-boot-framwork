package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import quick.start.boot.upload.DownloadProperties;
import quick.start.boot.upload.DownloadRequest;
import quick.start.boot.upload.FileStorage;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

final class DefaultS3DownloadOperations implements S3DownloadOperations {

    private final FileStorage storage;

    private final S3Presigner presigner;

    private final S3UploadOptions options;

    private final Duration duration;

    private final Clock clock;

    DefaultS3DownloadOperations(FileStorage storage, S3Presigner presigner, S3UploadOptions options,
            DownloadProperties properties, Clock clock) {
        properties.validateSignatureDuration();
        this.storage = storage;
        this.presigner = presigner;
        this.options = options;
        this.duration = properties.signatureDuration();
        this.clock = clock;
    }

    @Override
    public DownloadUrl presign(DownloadRequest request) throws IOException {
        URI location = request.file().location();
        String key = S3FileStorage.objectKey(options, location);
        try {
            var head = storage.metadata(request.file());
            if (!head.equals(request.file().metadata())) {
                throw new IOException("Completed file representation changed");
            }
            // versionId 固定对象版本；未启用版本管理时通过签名 If-Match 拒绝下载被替换的对象。
            var get = GetObjectRequest.builder()
                .bucket(options.bucket())
                .key(key)
                .versionId(head.versionId())
                .ifMatch(head.eTag())
                .responseContentType(head.contentType())
                .responseContentDisposition(request.contentDisposition())
                .responseCacheControl("private, no-store")
                .build();
            var signed = presigner.presignGetObject(
                    GetObjectPresignRequest.builder().signatureDuration(duration).getObjectRequest(get).build());
            var headers = new java.util.LinkedHashMap<>(signed.signedHeaders());
            headers.entrySet().removeIf(entry -> entry.getKey().equalsIgnoreCase(HttpHeaders.HOST));
            return new DownloadUrl(URI.create(signed.url().toExternalForm()), headers, clock.instant().plus(duration),
                    head.eTag(), head.versionId());
        }
        catch (SdkException exception) {
            throw new IOException("S3 download authorization failed", exception);
        }
    }

}
