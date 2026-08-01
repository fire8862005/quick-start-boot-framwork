package org.dw.netty.core.management;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 本地连接目录测试。
 */
class LocalConnectionDirectoryTest {

    @Test
    void shouldFallbackToCurrentNodeWhenRegisteringWithoutNodeId() {
        LocalConnectionDirectory connectionDirectory = new LocalConnectionDirectory("node-a");

        boolean registered = connectionDirectory.registerConnection("conn-1", null, "127.0.0.1:9000");

        assertThat(registered).isTrue();
        assertThat(connectionDirectory.getNodeId("conn-1")).isEqualTo("node-a");
        assertThat(connectionDirectory.exists("conn-1")).isTrue();
    }

    @Test
    void shouldRemoveConnectionFromDirectory() {
        LocalConnectionDirectory connectionDirectory = new LocalConnectionDirectory("node-a");
        connectionDirectory.registerConnection("conn-1", "node-b", "127.0.0.1:9000");

        boolean removed = connectionDirectory.unregisterConnection("conn-1");

        assertThat(removed).isTrue();
        assertThat(connectionDirectory.exists("conn-1")).isFalse();
    }

}
