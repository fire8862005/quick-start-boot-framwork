package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class UploadCleanupSchedulerTest {

    @Test
    void cleanupDiscoversTasksWithoutScopeConfiguration() throws IOException {
        var operations = mock(UploadOperations.class);
        var scheduler = new UploadCleanupScheduler(operations::cleanExpired);

        scheduler.runCleanup();

        verify(operations).cleanExpired();
    }

    @Test
    void cleanupConfigurationRequiresPositiveInterval() {
        for (Duration interval : new Duration[] { Duration.ZERO, Duration.ofMillis(-1), Duration.ofNanos(1) }) {
            assertThatThrownBy(() -> new UploadCleanupProperties(true, interval))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void failureDoesNotStopNextScheduledRun() throws IOException {
        var operations = mock(UploadOperations.class);
        when(operations.cleanExpired()).thenThrow(new IOException("unavailable"))
            .thenThrow(new IllegalStateException("backend unavailable"))
            .thenReturn(1);
        var scheduler = new UploadCleanupScheduler(operations::cleanExpired);
        scheduler.runCleanup();
        scheduler.runCleanup();
        scheduler.runCleanup();
        verify(operations, org.mockito.Mockito.times(3)).cleanExpired();
    }

}
