package org.dw.netty.core.management;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 内存连接别名注册表测试。
 */
class InMemoryConnectionAliasRegistryTest {

    @Test
    void shouldRebindAliasAndRemoveOldConnectionReference() {
        InMemoryConnectionAliasRegistry registry = new InMemoryConnectionAliasRegistry();

        assertThat(registry.bindAlias("user", "dw", "conn-1")).isTrue();
        assertThat(registry.resolveConnectionId("user", "dw")).isEqualTo("conn-1");

        assertThat(registry.bindAlias("user", "dw", "conn-2")).isTrue();
        assertThat(registry.resolveConnectionId("user", "dw")).isEqualTo("conn-2");

        registry.unbindAll("conn-1");
        assertThat(registry.resolveConnectionId("user", "dw")).isEqualTo("conn-2");
    }

    @Test
    void shouldUnbindAllAliasesForConnection() {
        InMemoryConnectionAliasRegistry registry = new InMemoryConnectionAliasRegistry();
        registry.bindAlias("user", "dw", "conn-1");
        registry.bindAlias("session", "s-1", "conn-1");

        registry.unbindAll("conn-1");

        assertThat(registry.resolveConnectionId("user", "dw")).isNull();
        assertThat(registry.resolveConnectionId("session", "s-1")).isNull();
    }

}
