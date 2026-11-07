package quick.start.boot.upload.s3;

import org.springframework.http.MediaType;
import org.springframework.util.unit.DataSize;

/** 两种上传模式共用的 S3 协议约束和对象元数据约定。 */
final class S3UploadProtocol {

    static final int FIRST_PART_NUMBER = 1;

    static final int MAX_PARTS = 10_000;

    static final int LIST_PARTS_PAGE_SIZE = 1_000;

    static final long MAX_OBJECT_SIZE = 5L << 40;

    static final int MAX_OBJECT_KEY_BYTES = 1_024;

    static final long MIN_PART_SIZE = DataSize.ofMegabytes(5).toBytes();

    static final long MAX_PART_SIZE = DataSize.ofGigabytes(5).toBytes();

    static final int SHA256_BYTES = 32;

    static final String SHA256_HEX_PATTERN = "[0-9a-fA-F]{64}";

    static final String LOWERCASE_SHA256_HEX_PATTERN = "[0-9a-f]{64}";

    static final String SERVER_STORAGE_KEY_PATTERN = LOWERCASE_SHA256_HEX_PATTERN + "/" + LOWERCASE_SHA256_HEX_PATTERN;

    static final String HASH_METADATA = "sha256";

    static final String DIRECT_UPLOAD_ID_METADATA = "direct-upload-id";

    static final String DIRECT_KEY_PREFIX = "direct/";

    static final String CONTENT_TYPE = MediaType.APPLICATION_OCTET_STREAM_VALUE;

    static final String LOCATION_SCHEME = "s3";

    static final String NO_SUCH_BUCKET = "NoSuchBucket";

    static final String NO_SUCH_UPLOAD = "NoSuchUpload";

    private S3UploadProtocol() {
    }

    static boolean isMissingObject(software.amazon.awssdk.services.s3.model.S3Exception exception) {
        return exception.statusCode() == 404 && (exception.awsErrorDetails() == null
                || !NO_SUCH_BUCKET.equals(exception.awsErrorDetails().errorCode()));
    }

}
