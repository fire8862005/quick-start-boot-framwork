package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadTaskDiscoveryTest {

    @TempDir
    Path root;

    @Test
    void discoversOnlyTaskDirectoriesAcrossAllHashedScopes() throws Exception {
        Path first = Files.createDirectories(root.resolve("a".repeat(64)).resolve("1".repeat(32)));
        Path second = Files.createDirectories(root.resolve("b".repeat(64)).resolve("2".repeat(32)));
        Files.createDirectories(root.resolve("business-name").resolve("3".repeat(32)));
        Files.createDirectories(first.getParent().resolve("not-a-task"));
        Files.createFile(first.getParent().resolve("4".repeat(32)));
        Files.createFile(root.resolve("c".repeat(64)));
        var visited = new ArrayList<Path>();
        assertThat(UploadTaskDiscovery.clean(root, "[0-9a-f]{32}", task -> {
            visited.add(task);
            return 1;
        })).isEqualTo(2);
        assertThat(visited).containsExactlyInAnyOrder(first, second);
    }

    @Test
    void failuresDoNotSkipOtherTasksOrScopes() throws Exception {
        var visited = new ArrayList<Path>();
        for (String scope : new String[] { "a", "b" }) {
            for (String id : new String[] { "1", "2" }) {
                Files.createDirectories(root.resolve(scope.repeat(64)).resolve(id.repeat(32)));
            }
        }
        assertThatThrownBy(() -> UploadTaskDiscovery.clean(root, "[0-9a-f]{32}", task -> {
            visited.add(task);
            if (task.getFileName().toString().startsWith("1")) {
                throw new IOException("retry");
            }
            return 1;
        })).isInstanceOf(IOException.class);
        assertThat(visited).hasSize(4);
    }

    @Test
    void rejectsSymbolicScopesAndTasksWithoutTouchingOutsideFiles() throws Exception {
        Path workspace = Files.createDirectory(root.resolve("workspace"));
        Path outside = Files.createDirectory(root.resolve("outside"));
        Path sentinel = Files.writeString(outside.resolve("sentinel"), "keep");
        Path scope = Files.createDirectories(workspace.resolve("a".repeat(64)));
        try {
            Files.createSymbolicLink(workspace.resolve("b".repeat(64)), outside);
            Files.createSymbolicLink(scope.resolve("1".repeat(32)), outside);
        }
        catch (IOException | UnsupportedOperationException ex) {
            org.junit.jupiter.api.Assumptions.abort("Symbolic links unavailable: " + ex);
        }
        var visited = new ArrayList<Path>();
        assertThatThrownBy(() -> UploadTaskDiscovery.clean(workspace, "[0-9a-f]{32}", task -> {
            visited.add(task);
            return 1;
        })).isInstanceOf(IOException.class).satisfies(ex -> assertThat(ex.getSuppressed()).hasSize(2));
        assertThat(visited).isEmpty();
        assertThat(Files.readString(sentinel)).isEqualTo("keep");
    }

}
