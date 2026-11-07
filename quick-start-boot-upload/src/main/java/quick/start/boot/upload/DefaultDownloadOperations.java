package quick.start.boot.upload;

import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRange;

/** HTTP 下载语义集中处理，存储仅提供元数据快照和固定版本的区间流。 */
final class DefaultDownloadOperations implements DownloadOperations {

    private final FileStorage storage;

    private final Clock clock;

    DefaultDownloadOperations(FileStorage storage) {
        this(storage, Clock.systemUTC());
    }

    DefaultDownloadOperations(FileStorage storage, Clock clock) {
        this.storage = java.util.Objects.requireNonNull(storage, "storage");
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    @Override
    public FileMetadata metadata(StoredFile file) throws IOException {
        FileMetadata metadata = storage.metadata(file);
        if (!metadata.equals(file.metadata())) {
            throw new IOException("Completed file representation changed");
        }
        return metadata;
    }

    @Override
    public DownloadResponse prepare(DownloadRequest request, HttpMethod method, HttpHeaders headers)
            throws IOException {
        if (!HttpMethod.GET.equals(method) && !HttpMethod.HEAD.equals(method)) {
            throw new IllegalArgumentException("Only GET and HEAD are supported");
        }
        FileMetadata snapshot = metadata(request.file());
        HttpHeaders response = new HttpHeaders();
        response.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        response.setETag(snapshot.eTag());
        if (snapshot.lastModified() != null) {
            response.setLastModified(snapshot.lastModified().toEpochMilli());
        }
        response.set(HttpHeaders.CONTENT_TYPE, snapshot.contentType());
        response.set(HttpHeaders.CONTENT_DISPOSITION, request.contentDisposition());
        response.set(HttpHeaders.CACHE_CONTROL, "private, no-store");
        response.set("X-Content-Type-Options", "nosniff");
        int condition = preconditions(headers, snapshot);
        if (condition != 200) {
            if (condition == 412) {
                response.setContentLength(0);
            }
            return empty(condition, response);
        }
        if (HttpMethod.HEAD.equals(method)) {
            response.setContentLength(snapshot.fileSize());
            return empty(200, response);
        }
        return prepareGet(request, headers, snapshot, response);
    }

    private DownloadResponse prepareGet(DownloadRequest request, HttpHeaders headers, FileMetadata snapshot,
            HttpHeaders response) {
        long start = 0;
        long length = snapshot.fileSize();
        int status = 200;
        String range = headers.getFirst(HttpHeaders.RANGE);
        if (range != null && range.startsWith("bytes=")
                && matchesIfRange(headers.getFirst(HttpHeaders.IF_RANGE), snapshot)) {
            try {
                var ranges = HttpRange.parseRanges(range);
                // 多区间请求可返回完整表示；标准单区间承担断点恢复及并行下载。
                if (ranges.size() == 1) {
                    start = ranges.get(0).getRangeStart(snapshot.fileSize());
                    long end = ranges.get(0).getRangeEnd(snapshot.fileSize());
                    if (end < start) {
                        throw new IllegalArgumentException("Unsatisfiable range");
                    }
                    length = end - start + 1;
                    status = 206;
                    response.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + snapshot.fileSize());
                }
            }
            catch (IllegalArgumentException exception) {
                response.set(HttpHeaders.CONTENT_RANGE, "bytes */" + snapshot.fileSize());
                response.setContentLength(0);
                return empty(416, response);
            }
        }
        response.setContentLength(length);
        long offset = start;
        long count = length;
        return new DownloadResponse(status, response, output -> write(request.file(), snapshot, offset, count, output));
    }

    private DownloadResponse empty(int status, HttpHeaders headers) {
        return new DownloadResponse(status, headers, output -> {
        });
    }

    private int preconditions(HttpHeaders headers, FileMetadata snapshot) {
        String match = tagHeader(headers, HttpHeaders.IF_MATCH);
        if (match != null && !matchesTags(match, snapshot.eTag(), false)) {
            return 412;
        }
        if (match == null && modifiedAfter(snapshot, date(headers.getFirst(HttpHeaders.IF_UNMODIFIED_SINCE)))) {
            return 412;
        }
        String none = tagHeader(headers, HttpHeaders.IF_NONE_MATCH);
        if (none != null) {
            return matchesTags(none, snapshot.eTag(), true) ? 304 : 200;
        }
        return modifiedSince(headers, snapshot);
    }

    private int modifiedSince(HttpHeaders headers, FileMetadata snapshot) {
        Instant modifiedSince = date(headers.getFirst(HttpHeaders.IF_MODIFIED_SINCE));
        return modifiedSince != null && snapshot.lastModified() != null && !modifiedAfter(snapshot, modifiedSince) ? 304
                : 200;
    }

    private String tagHeader(HttpHeaders headers, String name) {
        var values = headers.get(name);
        return values == null ? null : String.join(",", values);
    }

    private boolean modifiedAfter(FileMetadata snapshot, Instant date) {
        return date != null && snapshot.lastModified() != null
                && snapshot.lastModified().getEpochSecond() > date.getEpochSecond();
    }

    private boolean matchesTags(String value, String tag, boolean weakAllowed) {
        if (value.trim().equals("*")) {
            return true;
        }
        // ETag 的 opaque-tag 可包含逗号，不能按逗号拆分后比较。
        var matcher = java.util.regex.Pattern.compile("(?:W/)?\"[^\"]*\"").matcher(value);
        int end = 0;
        boolean matched = false;
        while (matcher.find()) {
            String separator = value.substring(end, matcher.start()).trim();
            if (!separator.equals(end == 0 ? "" : ",")) {
                return false;
            }
            String candidate = matcher.group();
            if (weakAllowed && candidate.startsWith("W/")) {
                candidate = candidate.substring(2);
            }
            matched |= candidate.equals(tag);
            end = matcher.end();
        }
        return matched && value.substring(end).isBlank();
    }

    private boolean matchesIfRange(String value, FileMetadata snapshot) {
        if (value == null || value.equals(snapshot.eTag())) {
            return true;
        }
        Instant date = date(value);
        return date != null && snapshot.lastModified() != null
                && snapshot.lastModified().toEpochMilli() <= clock.millis() - 60_000
                && date.getEpochSecond() == snapshot.lastModified().getEpochSecond();
    }

    private Instant date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        }
        catch (DateTimeParseException exception) {
            return null;
        }
    }

    private void write(StoredFile file, FileMetadata snapshot, long offset, long length, OutputStream output)
            throws IOException {
        try (var input = storage.open(file, snapshot, offset, length)) {
            byte[] buffer = new byte[64 * 1024];
            long remaining = length;
            while (remaining > 0) {
                int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read < 0) {
                    throw new EOFException("Download file was truncated");
                }
                output.write(buffer, 0, read);
                remaining -= read;
            }
        }
    }

}
