package quick.start.boot.core.upload;

import org.springframework.http.MediaType;

/** 文件级媒体类型，不推测文件内容。 */
public final class UploadContentTypes {

    public static final String DEFAULT = MediaType.APPLICATION_OCTET_STREAM_VALUE;

    private static final int MAX_LENGTH = 256;

    private UploadContentTypes() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return DEFAULT;
        }
        if (value.isBlank() || value.length() > MAX_LENGTH || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid upload content type");
        }
        MediaType type = MediaType.parseMediaType(value);
        if (type.isWildcardType() || type.isWildcardSubtype()) {
            throw new IllegalArgumentException("Upload content type must be concrete");
        }
        return type.toString();
    }

}
