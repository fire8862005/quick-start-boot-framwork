package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

class DefaultDownloadOperationsTest {

    @TempDir
    Path root;

    private DefaultDownloadOperations downloads;

    private DownloadRequest request;

    @BeforeEach
    void prepareCompletedFile() throws Exception {
        byte[] bytes = "0123456789".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Path verified = Files.write(root.resolve("verified"), bytes);
        Files.setLastModifiedTime(verified, FileTime.fromMillis(System.currentTimeMillis() - 120_000));
        var storage = new LocalFileStorage(root.resolve("files"));
        var result = storage.store("a".repeat(64) + "/" + "b".repeat(64), verified, bytes.length,
                UploadHashes.sha256(new ByteArrayInputStream(bytes)), "application/pdf", "合同.pdf");
        request = new DownloadRequest(result);
        downloads = new DefaultDownloadOperations(new LocalFileStorage(root.resolve("files")));
    }

    @Test
    void fullDownloadIncludesMetadataAndDoesNotRequireTasks() throws Exception {
        var response = downloads.prepare(request, HttpMethod.GET, new HttpHeaders());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(body(response)).isEqualTo("0123456789");
        assertThat(response.headers().getContentLength()).isEqualTo(10);
        assertThat(response.headers().getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("application/pdf");
        assertThat(response.headers().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("filename*=UTF-8''");
        assertThat(response.headers().getETag()).startsWith("\"").endsWith("\"");
        assertThat(response.headers().getFirst(HttpHeaders.ACCEPT_RANGES)).isEqualTo("bytes");
        assertThat(root.resolve("tasks")).doesNotExist();
        assertThat(downloads.metadata(request.file())).isEqualTo(request.file().metadata());
        assertThat(request.fileName()).isEqualTo("合同.pdf");
        assertThat(new DownloadRequest(request.file(), "重命名.pdf").fileName()).isEqualTo("重命名.pdf");
    }

    @ParameterizedTest
    @CsvSource({ "bytes=0-0, 0, bytes 0-0/10", "bytes=4-, 456789, bytes 4-9/10", "bytes=2-99, 23456789, bytes 2-9/10",
            "bytes=-3, 789, bytes 7-9/10", "bytes=-99, 0123456789, bytes 0-9/10" })
    void readsOnlyRequestedBytes(String range, String expected, String contentRange) throws Exception {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, range);
        var response = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(response.statusCode()).isEqualTo(206);
        assertThat(body(response)).isEqualTo(expected);
        assertThat(response.headers().getContentLength()).isEqualTo(expected.length());
        assertThat(response.headers().getFirst(HttpHeaders.CONTENT_RANGE)).isEqualTo(contentRange);
    }

    @ParameterizedTest
    @ValueSource(strings = { "bytes=10-", "bytes=9-2", "bytes=-0", "bytes=abc", "bytes=999999999999999999999-" })
    void unsatisfiableOrInvalidRangesReturn416(String range) throws Exception {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, range);
        var response = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(response.statusCode()).isEqualTo(416);
        assertThat(response.headers().getContentLength()).isZero();
        assertThat(response.headers().getFirst(HttpHeaders.CONTENT_RANGE)).isEqualTo("bytes */10");
        assertThat(body(response)).isEmpty();
    }

    @Test
    void resumesOnlyWhenIfRangeMatchesAndIgnoresWeakValidators() throws Exception {
        var full = downloads.prepare(request, HttpMethod.GET, new HttpHeaders());
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=5-");
        headers.set(HttpHeaders.IF_RANGE, full.headers().getETag());
        assertThat(body(downloads.prepare(request, HttpMethod.GET, headers))).isEqualTo("56789");
        headers.set(HttpHeaders.IF_RANGE, "W/" + full.headers().getETag());
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
        headers.set(HttpHeaders.IF_RANGE, full.headers().getFirst(HttpHeaders.LAST_MODIFIED));
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(206);
        Files.setLastModifiedTime(Path.of(request.file().location()), FileTime.fromMillis(System.currentTimeMillis()));
        assertThatThrownBy(() -> downloads.prepare(request, HttpMethod.GET, headers)).isInstanceOf(IOException.class)
            .hasMessageContaining("changed");
        refreshReference();
        var fresh = downloads.prepare(request, HttpMethod.HEAD, new HttpHeaders());
        headers.set(HttpHeaders.IF_RANGE, fresh.headers().getFirst(HttpHeaders.LAST_MODIFIED));
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
        Files.setLastModifiedTime(Path.of(request.file().location()),
                FileTime.fromMillis(full.headers().getLastModified() + 10_000));
        refreshReference();
        headers.set(HttpHeaders.IF_RANGE, full.headers().getETag());
        var changed = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(changed.headers().getETag()).isNotEqualTo(full.headers().getETag());
    }

    @Test
    void headIgnoresRangeAndDoesNotOpenFileBody() throws Exception {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=3-");
        var response = downloads.prepare(request, HttpMethod.HEAD, headers);
        Files.delete(Path.of(request.file().location()));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().getContentLength()).isEqualTo(10);
        assertThat(body(response)).isEmpty();
    }

    @Test
    void ifRangeDateBecomesStrongAtExactlySixtySeconds() throws Exception {
        var modified = request.file().metadata().lastModified();
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=1-1");
        headers.set(HttpHeaders.IF_RANGE, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
            .format(modified.atZone(java.time.ZoneOffset.UTC)));
        var storage = new LocalFileStorage(root.resolve("files"));
        var exact = new DefaultDownloadOperations(storage,
                java.time.Clock.fixed(modified.plusSeconds(60), java.time.ZoneOffset.UTC));
        assertThat(exact.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(206);
        var early = new DefaultDownloadOperations(storage,
                java.time.Clock.fixed(modified.plusSeconds(60).minusMillis(1), java.time.ZoneOffset.UTC));
        assertThat(early.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
    }

    @Test
    void oneByteFileAcceptsAFullRangeAndRejectsAnEmptySuffix() throws Exception {
        var path = Path.of(request.file().location());
        Files.write(path, new byte[] { 65 });
        var file = new LocalFileStorage(root.resolve("files"))
            .find("a".repeat(64) + "/" + "b".repeat(64), 1, "a".repeat(64), "text/plain", "single")
            .orElseThrow();
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=0-");
        var response = downloads.prepare(new DownloadRequest(file), HttpMethod.GET, headers);
        assertThat(response.statusCode()).isEqualTo(206);
        assertThat(body(response)).isEqualTo("A");
        headers.set(HttpHeaders.RANGE, "bytes=-0");
        assertThat(downloads.prepare(new DownloadRequest(file), HttpMethod.GET, headers).statusCode()).isEqualTo(416);
    }

    @Test
    void multipleRangesAndUnknownUnitsReturnFullRepresentation() throws Exception {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=0-1,4-5");
        assertThat(body(downloads.prepare(request, HttpMethod.GET, headers))).isEqualTo("0123456789");
        headers.set(HttpHeaders.RANGE, "items=1-3");
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
    }

    @Test
    void concurrentRangesAndDisconnectedClientDoNotShareTransferState() throws Exception {
        var entered = new CountDownLatch(3);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(3);
        try {
            var futures = List
                .<Callable<String>>of(() -> concurrentBody("bytes=0-3", false, entered, release),
                        () -> concurrentBody("bytes=7-", false, entered, release),
                        () -> concurrentBody("bytes=4-6", true, entered, release))
                .stream()
                .map(executor::submit)
                .toList();
            assertThat(entered.await(10, TimeUnit.SECONDS)).as("all bodies are actively streaming").isTrue();
            release.countDown();
            assertThat(futures.get(0).get(10, TimeUnit.SECONDS)).isEqualTo("0123");
            assertThat(futures.get(1).get(10, TimeUnit.SECONDS)).isEqualTo("789");
            assertThat(futures.get(2).get(10, TimeUnit.SECONDS)).isEqualTo("disconnected");
            assertThat(body(downloads.prepare(request, HttpMethod.GET, new HttpHeaders()))).isEqualTo("0123456789");
        }
        finally {
            release.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private String concurrentBody(String range, boolean disconnect, CountDownLatch entered, CountDownLatch release)
            throws Exception {
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, range);
        var response = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(response.statusCode()).isEqualTo(206);
        var bytes = new ByteArrayOutputStream();
        var output = new java.io.OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw new AssertionError("Expected block transfer");
            }

            @Override
            public void write(byte[] buffer, int start, int length) throws IOException {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new IOException("Concurrent transfer was not released");
                    }
                }
                catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException(exception);
                }
                if (disconnect) {
                    throw new IOException("disconnected");
                }
                bytes.write(buffer, start, length);
            }
        };
        if (disconnect) {
            assertThatThrownBy(() -> response.writeTo(output)).isInstanceOf(IOException.class)
                .hasMessage("disconnected");
            return "disconnected";
        }
        response.writeTo(output);
        assertThat(response.headers().getContentLength()).isEqualTo(bytes.size());
        return bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void rejectsOutsidePathsHeaderInjectionAndMutationBeforeStreaming() throws Exception {
        var outside = new StoredFile(root.resolve("verified").toUri(), "file.bin", "a".repeat(64),
                new quick.start.boot.upload.FileMetadata(10, "text/plain", "\"tag\"", null, null));
        assertThatThrownBy(
                () -> downloads.prepare(new DownloadRequest(outside, "file"), HttpMethod.GET, new HttpHeaders()))
            .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> new DownloadRequest(request.file(), "file\r\nInjected: yes"))
            .isInstanceOf(IllegalArgumentException.class);
        var response = downloads.prepare(request, HttpMethod.GET, new HttpHeaders());
        Files.setLastModifiedTime(Path.of(request.file().location()),
                FileTime.fromMillis(response.headers().getLastModified() + 10_000));
        assertThatThrownBy(() -> body(response)).isInstanceOf(IOException.class).hasMessageContaining("changed");
    }

    @Test
    void handlesEmptyFilesAndLongOffsetsWithoutLoadingEntireFile() throws Exception {
        Path path = Path.of(request.file().location());
        Files.write(path, new byte[0]);
        var storage = new LocalFileStorage(root.resolve("files"));
        var empty = new DownloadRequest(
                storage.find("a".repeat(64) + "/" + "b".repeat(64), 0, "a".repeat(64), "text/plain", "empty")
                    .orElseThrow());
        assertThat(body(downloads.prepare(empty, HttpMethod.GET, new HttpHeaders()))).isEmpty();
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=0-");
        assertThat(downloads.prepare(empty, HttpMethod.GET, headers).statusCode()).isEqualTo(416);
        long offset = (long) Integer.MAX_VALUE + 100;
        path = path.getParent().getParent().resolve("c".repeat(64)).resolve("content.bin");
        Files.createDirectories(path.getParent());
        try (var channel = Files.newByteChannel(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                StandardOpenOption.SPARSE)) {
            channel.position(offset);
            channel.write(java.nio.ByteBuffer.wrap(new byte[] { 65 }));
        }
        var large = new DownloadRequest(
                storage.find("a".repeat(64) + "/" + "c".repeat(64), offset + 1, "a".repeat(64), "text/plain", "large")
                    .orElseThrow());
        headers.set(HttpHeaders.RANGE, "bytes=" + offset + "-");
        assertThat(body(downloads.prepare(large, HttpMethod.GET, headers))).isEqualTo("A");
    }

    private String body(DownloadResponse response) throws IOException {
        var output = new ByteArrayOutputStream();
        response.writeTo(output);
        return output.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private void refreshReference() throws IOException {
        var file = request.file();
        request = new DownloadRequest(new LocalFileStorage(root.resolve("files"))
            .find("a".repeat(64) + "/" + "b".repeat(64), file.fileSize(), file.sha256(), file.contentType(),
                    file.fileName())
            .orElseThrow());
    }

    @Test
    void preconditionsUseStrongMatchWeakNoneMatchAndProtocolPriority() throws Exception {
        var full = downloads.prepare(request, HttpMethod.HEAD, new HttpHeaders());
        String tag = full.headers().getETag();
        String date = full.headers().getFirst(HttpHeaders.LAST_MODIFIED);
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.IF_MATCH, "W/" + tag);
        headers.set(HttpHeaders.RANGE, "bytes=99-");
        var failed = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(failed.statusCode()).isEqualTo(412);
        assertThat(failed.headers().getContentLength()).isZero();
        assertThat(body(failed)).isEmpty();
        assertThat(failed.headers().getFirst(HttpHeaders.CONTENT_RANGE)).isNull();
        headers.set(HttpHeaders.IF_MATCH, "\"other\"");
        headers.add(HttpHeaders.IF_MATCH, tag);
        headers.set(HttpHeaders.IF_UNMODIFIED_SINCE, "Thu, 01 Jan 1970 00:00:00 GMT");
        headers.set(HttpHeaders.IF_NONE_MATCH, "W/" + tag);
        var unchanged = downloads.prepare(request, HttpMethod.GET, headers);
        assertThat(unchanged.statusCode()).isEqualTo(304);
        assertThat(body(unchanged)).isEmpty();
        assertThat(unchanged.headers().getContentLength()).isEqualTo(-1);
        headers.clear();
        headers.set(HttpHeaders.IF_MODIFIED_SINCE, date);
        assertThat(downloads.prepare(request, HttpMethod.HEAD, headers).statusCode()).isEqualTo(304);
        headers.set(HttpHeaders.IF_NONE_MATCH, "\"other\"");
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
        headers.clear();
        headers.set(HttpHeaders.IF_UNMODIFIED_SINCE, "Thu, 01 Jan 1970 00:00:00 GMT");
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(412);
        headers.set(HttpHeaders.IF_UNMODIFIED_SINCE, "invalid date");
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(200);
        headers.set(HttpHeaders.IF_NONE_MATCH, "*");
        assertThat(downloads.prepare(request, HttpMethod.GET, headers).statusCode()).isEqualTo(304);
        Files.delete(Path.of(request.file().location()));
        assertThat(body(unchanged)).isEmpty();
    }

    @Test
    void customStorageOwnsLocationAndStreamsAreBoundedAndClosedOnFailure() throws Exception {
        var storage = org.mockito.Mockito.mock(FileStorage.class);
        var snapshot = new FileMetadata(3, "text/plain", "\"opaque,tag\"", null, null);
        var file = new StoredFile(java.net.URI.create("custom:object"), "file.bin", null, snapshot);
        org.mockito.Mockito.when(storage.metadata(file)).thenReturn(snapshot);
        var input = org.mockito.Mockito.spy(new ByteArrayInputStream(new byte[] { 65, 66, 67 }));
        org.mockito.Mockito.when(storage.open(file, snapshot, 1, 2)).thenReturn(input);
        var custom = new DefaultDownloadOperations(storage);
        var req = new DownloadRequest(file, "custom.txt");
        var headers = new HttpHeaders();
        headers.set(HttpHeaders.IF_NONE_MATCH, "\"other\", W/\"opaque,tag\"");
        assertThat(custom.prepare(req, HttpMethod.GET, headers).statusCode()).isEqualTo(304);
        org.mockito.Mockito.verify(storage, org.mockito.Mockito.never())
            .open(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                    org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
        headers.clear();
        headers.set(HttpHeaders.RANGE, "bytes=1-");
        var response = custom.prepare(req, HttpMethod.GET, headers);
        assertThat(body(response)).isEqualTo("AB");
        org.mockito.Mockito.verify(input).close();
        var truncated = org.mockito.Mockito.spy(new ByteArrayInputStream(new byte[] { 65 }));
        org.mockito.Mockito.when(storage.open(file, snapshot, 1, 2)).thenReturn(truncated);
        assertThatThrownBy(() -> body(response)).isInstanceOf(java.io.EOFException.class);
        org.mockito.Mockito.verify(truncated).close();
        var brokenOutput = org.mockito.Mockito.spy(new ByteArrayInputStream(new byte[] { 65, 66 }));
        org.mockito.Mockito.when(storage.open(file, snapshot, 1, 2)).thenReturn(brokenOutput);
        assertThatThrownBy(() -> response.writeTo(new java.io.OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw new IOException("disconnected");
            }
        })).hasMessage("disconnected");
        org.mockito.Mockito.verify(brokenOutput).close();
        assertThatThrownBy(() -> new FileMetadata(3, "text/plain", "W/\"weak\"", null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> snapshot.validateRange(2, Long.MAX_VALUE))
            .isInstanceOf(IllegalArgumentException.class);
    }

}
