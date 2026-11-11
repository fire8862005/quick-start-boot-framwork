package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class UploadCleanupBatchTest {

    @Test
    void returnsOnlyRemovedTaskCount() throws IOException {
        assertThat(UploadCleanupBatch.clean(List.of("active", "expired-a", "expired-b"),
                id -> id.startsWith("expired") ? 1 : 0))
            .isEqualTo(2);
        assertThat(UploadCleanupBatch.clean(List.of(), id -> 1)).isZero();
    }

    @Test
    void processesRemainingTasksAndReportsAllFailures() {
        var visited = new ArrayList<String>();
        assertThatThrownBy(() -> UploadCleanupBatch.clean(List.of("failed-a", "ok", "failed-b"), id -> {
            visited.add(id);
            if (id.startsWith("failed")) {
                throw new IOException(id);
            }
            return 1;
        })).isInstanceOf(IOException.class).satisfies(error -> {
            assertThat(error.getSuppressed()).extracting(Throwable::getMessage).containsExactly("failed-a", "failed-b");
        });
        assertThat(visited).containsExactly("failed-a", "ok", "failed-b");
    }

}
