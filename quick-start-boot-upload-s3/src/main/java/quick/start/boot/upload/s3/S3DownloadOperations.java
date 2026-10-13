package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import quick.start.boot.upload.DownloadRequest;

/** 业务鉴权后签发 GET 下载授权；客户端自行携带 Range，组件不代理文件字节。 */
public interface S3DownloadOperations {

    DownloadUrl presign(DownloadRequest request) throws IOException;

    record DownloadUrl(URI url, Map<String, List<String>> headers, Instant expiresAt, String eTag, String versionId) {
        public DownloadUrl {
            headers = headers.entrySet()
                .stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        entry -> List.copyOf(entry.getValue())));
        }
    }

}
