package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class UploadCleanupSchedulerTest {

    @Test
    void cleanupRunsForConfiguredScopes() throws IOException {
        var operations = mock(UploadOperations.class);
        var scheduler = new UploadCleanupScheduler(operations::cleanExpired,
                new UploadCleanupProperties(true, Duration.ofHours(1), List.of("tenant-a", "tenant-b")),
                UploadScopePolicy::requireValid);

        scheduler.runCleanup();

        verify(operations).cleanExpired("tenant-a");
        verify(operations).cleanExpired("tenant-b");
    }

    @Test
    void cleanupConfigurationRequiresPositiveIntervalAndNonBlankScopes() {
        assertThatThrownBy(() -> new UploadCleanupProperties(true, Duration.ZERO, List.of("tenant")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadCleanupProperties(true, Duration.ofHours(1), List.of(" ")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void failureDoesNotSkipOtherScopesAndNextRunRetriesIt() throws IOException {
        var operations = mock(UploadOperations.class);
        when(operations.cleanExpired("tenant-a")).thenThrow(new IOException("unavailable")).thenReturn(1);
        var scheduler = new UploadCleanupScheduler(operations::cleanExpired,
                new UploadCleanupProperties(true, Duration.ofHours(1), List.of("tenant-a", "tenant-b")),
                UploadScopePolicy::requireValid);
        scheduler.runCleanup();
        scheduler.runCleanup();
        verify(operations, org.mockito.Mockito.times(2)).cleanExpired("tenant-a");
        verify(operations, org.mockito.Mockito.times(2)).cleanExpired("tenant-b");
    }

}
