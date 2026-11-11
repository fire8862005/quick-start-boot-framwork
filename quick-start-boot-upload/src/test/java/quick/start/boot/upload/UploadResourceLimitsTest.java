package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class UploadResourceLimitsTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner(String... limits) {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.workspace=" + root,
                    "quick.start.boot.upload.idle-timeout=1s")
            .withPropertyValues(limits);
    }

    @Test
    void limitsPendingTasksPerScopeAndRecoversThemAfterRestart() {
        var configured = runner("quick.start.boot.upload.resources.max-active-tasks-per-scope=1");
        configured.run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var first = uploads.init("owner", request("first"));
            assertThat(uploads.init("owner", request("first")).uploadId()).isEqualTo(first.uploadId());
            assertThatThrownBy(() -> uploads.init("owner", request("second")))
                .isInstanceOf(IllegalStateException.class);
            assertThat(uploads.init("other", request("second")).completed()).isFalse();
        });
        configured.run(context -> assertThatThrownBy(
                () -> context.getBean(UploadOperations.class).init("owner", request("third")))
            .isInstanceOf(IllegalStateException.class));
    }

    @Test
    void reservesBothCopiesAcrossScopesAndReleasesOnlyAfterPublicationOrCleanup() {
        var configured = runner("quick.start.boot.upload.resources.max-staging-size=10B");
        configured.run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var file = request("first");
            var first = uploads.init("owner", file);
            assertThat(uploads.init("owner", file).uploadId()).isEqualTo(first.uploadId());
            assertThatThrownBy(() -> uploads.init("other", request("x"))).isInstanceOf(IllegalStateException.class);
            uploads.uploadChunk("owner", first.uploadId(), 1, input("first"), null);
            uploads.complete("owner", first.uploadId());
            assertThat(uploads.init("other", request("third")).completed()).isFalse();
        });
        configured.run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            assertThatThrownBy(() -> uploads.init("owner", request("x"))).isInstanceOf(IllegalStateException.class);
            try (var paths = Files.walk(root.resolve("tasks"))) {
                for (Path path : paths.filter(p -> p.getFileName().toString().equals("task.properties")).toList()) {
                    Files.setLastModifiedTime(path, FileTime.from(Instant.EPOCH));
                }
            }
            assertThat(uploads.cleanExpired("other")).isEqualTo(1);
            assertThat(uploads.init("owner", request("x")).completed()).isFalse();
        });
    }

    @Test
    void publicationLimitIsSharedBetweenInstancesAndReleasedAfterFailure() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        FileStorage backend = spy(new LocalFileStorage(root.resolve("files")));
        doAnswer(call -> {
            if (entered.getCount() != 0) {
                entered.countDown();
                assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
                throw new java.io.IOException("publication unavailable");
            }
            return call.callRealMethod();
        }).when(backend).store(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any(), any(), any());
        var configured = runner("quick.start.boot.upload.resources.max-concurrent-publishes=1")
            .withBean(FileStorage.class, () -> backend);
        configured.run(firstContext -> configured.run(secondContext -> {
            var first = firstContext.getBean(UploadOperations.class);
            var second = secondContext.getBean(UploadOperations.class);
            var one = first.init("owner", request("one"));
            var two = second.init("owner", request("two"));
            first.uploadChunk("owner", one.uploadId(), 1, input("one"), null);
            second.uploadChunk("owner", two.uploadId(), 1, input("two"), null);
            var executor = Executors.newSingleThreadExecutor();
            var running = executor.submit(() -> first.complete("owner", one.uploadId()));
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.complete("owner", two.uploadId()))
                    .isInstanceOf(IllegalStateException.class);
            }
            finally {
                release.countDown();
                executor.shutdown();
            }
            assertThatThrownBy(() -> running.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(java.io.IOException.class);
            assertThat(second.complete("owner", two.uploadId()).fileSize()).isEqualTo(3);
            assertThat(first.complete("owner", one.uploadId()).fileSize()).isEqualTo(3);
        }));
    }

    @Test
    void concurrentAdmissionsCannotOverbookTheWorkspace() throws Exception {
        var configured = runner("quick.start.boot.upload.resources.max-staging-size=10B");
        configured.run(firstContext -> configured.run(secondContext -> {
            var first = firstContext.getBean(UploadOperations.class);
            var second = secondContext.getBean(UploadOperations.class);
            var start = new CountDownLatch(1);
            var executor = Executors.newFixedThreadPool(2);
            try {
                var a = executor.submit(() -> admit(first, "first", start));
                var b = executor.submit(() -> admit(second, "other", start));
                start.countDown();
                assertThat(a.get(5, TimeUnit.SECONDS) + b.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            }
            finally {
                executor.shutdownNow();
            }
        }));
    }

    @ParameterizedTest
    @ValueSource(strings = { "max-active-tasks-per-scope=-1", "max-staging-size=-1B", "max-concurrent-publishes=-1",
            "max-active-tasks-per-scope=0", "max-staging-size=0B", "max-concurrent-publishes=0" })
    void invalidResourceLimitsFailBeforeCreatingDirectories(String property) {
        runner("quick.start.boot.upload.resources." + property).run(context -> {
            assertThat(context).hasFailed();
            assertThat(root.resolve("tasks")).doesNotExist();
        });
    }

    @Test
    void completedTaskWithUncleanedChunksKeepsItsReservationUntilRecovery() {
        runner("quick.start.boot.upload.resources.max-staging-size=10B").run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var task = uploads.init("owner", request("first"));
            uploads.uploadChunk("owner", task.uploadId(), 1, input("first"), null);
            uploads.complete("owner", task.uploadId());
            Path dir = root.resolve("tasks").resolve(UploadIntegrity.key("owner")).resolve(task.uploadId());
            Files.writeString(dir.resolve("1.part"), "first");
            assertThatThrownBy(() -> uploads.init("other", request("x")))
                .isInstanceOf(UploadLimitExceededException.class);
            uploads.complete("owner", task.uploadId());
            assertThat(uploads.init("other", request("third")).completed()).isFalse();
        });
    }

    @Test
    void removesCrashedMergeBeforeReplacingAChunk() {
        runner("quick.start.boot.upload.resources.max-staging-size=10B").run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var task = uploads.init("owner", request("first"));
            uploads.uploadChunk("owner", task.uploadId(), 1, input("first"), null);
            Path merging = root.resolve("tasks")
                .resolve(UploadIntegrity.key("owner"))
                .resolve(task.uploadId())
                .resolve(UploadPaths.MERGING);
            Files.writeString(merging, "first");
            var input = new ByteArrayInputStream("first".getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                @Override
                public synchronized int read(byte[] data, int offset, int length) {
                    assertThat(merging).doesNotExist();
                    return super.read(data, offset, length);
                }
            };
            uploads.uploadChunk("owner", task.uploadId(), 1, input, null);
            assertThat(uploads.complete("owner", task.uploadId()).fileSize()).isEqualTo(5);
        });
    }

    @Test
    void discardsCrashedChunkBeforeMergingWithinTheReservedSpace() throws Exception {
        FileStorage backend = spy(new LocalFileStorage(root.resolve("files")));
        doAnswer(call -> {
            Path file = call.getArgument(1);
            assertThat(file.resolveSibling(UploadPaths.CHUNK_TEMP)).doesNotExist();
            return call.callRealMethod();
        }).when(backend).store(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any(), any(), any());
        runner("quick.start.boot.upload.resources.max-staging-size=10B").withBean(FileStorage.class, () -> backend)
            .run(context -> {
                var uploads = context.getBean(UploadOperations.class);
                var task = uploads.init("owner", request("first"));
                uploads.uploadChunk("owner", task.uploadId(), 1, input("first"), null);
                Path dir = root.resolve("tasks").resolve(UploadIntegrity.key("owner")).resolve(task.uploadId());
                Files.writeString(dir.resolve(UploadPaths.CHUNK_TEMP), "first");
                assertThat(uploads.complete("owner", task.uploadId()).fileSize()).isEqualTo(5);
            });
    }

    private static int admit(UploadOperations uploads, String scope, CountDownLatch start) throws Exception {
        start.await();
        try {
            uploads.init(scope, request("first"));
            return 1;
        }
        catch (IllegalStateException exceeded) {
            return 0;
        }
    }

    private static UploadRequest request(String text) throws Exception {
        return new UploadRequest(text, text.length(), UploadHashes.sha256(input(text)), Math.max(1, text.length()));
    }

    private static ByteArrayInputStream input(String text) {
        return new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

}
