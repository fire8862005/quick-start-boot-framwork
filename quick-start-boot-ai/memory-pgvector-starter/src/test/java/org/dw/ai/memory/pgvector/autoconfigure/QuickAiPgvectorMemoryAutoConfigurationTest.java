package org.dw.ai.memory.pgvector.autoconfigure;

import javax.sql.DataSource;

import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.memory.pgvector.AgentJdbcSchemaInitializer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 pgvector starter 仍然维持“DataSource + VectorStore 同时存在才整体装配”的旧语义，
 * 避免一次重构把 starter 行为悄悄改成更宽松的 bundle 激活模式。
 */
class QuickAiPgvectorMemoryAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiPgvectorMemoryAutoConfiguration.class))
            .withPropertyValues("quick.ai.jdbc.initialize-schema=false");

    @Test
    void shouldNotCreatePersistenceBeansWhenOnlyJdbcInfrastructureExists() {
        this.contextRunner.withUserConfiguration(JdbcOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context).doesNotHaveBean(AgentJdbcSchemaInitializer.class);
                    assertThat(context).doesNotHaveBean(RunStore.class);
                    assertThat(context).doesNotHaveBean(CheckpointStore.class);
                    assertThat(context).doesNotHaveBean(AgentMemoryStore.class);
                });
    }

    @Test
    void shouldNotCreatePersistenceBeansWhenOnlyVectorStoreExists() {
        this.contextRunner.withUserConfiguration(VectorOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context).doesNotHaveBean(AgentJdbcSchemaInitializer.class);
                    assertThat(context).doesNotHaveBean(RunStore.class);
                    assertThat(context).doesNotHaveBean(CheckpointStore.class);
                    assertThat(context).doesNotHaveBean(AgentMemoryStore.class);
                });
    }

    @Test
    void shouldCreateAllPersistenceBeansWhenJdbcAndVectorStoreExist() {
        this.contextRunner.withUserConfiguration(JdbcAndVectorConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(AgentJdbcSchemaInitializer.class);
                    assertThat(context).hasSingleBean(RunStore.class);
                    assertThat(context).hasSingleBean(CheckpointStore.class);
                    assertThat(context).hasSingleBean(AgentMemoryStore.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class JdbcOnlyConfiguration {

        @Bean
        DataSource dataSource() {
            return Mockito.mock(DataSource.class);
        }

        @Bean
        JdbcTemplate jdbcTemplate() {
            return Mockito.mock(JdbcTemplate.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class VectorOnlyConfiguration {

        @Bean
        VectorStore vectorStore() {
            return Mockito.mock(VectorStore.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class JdbcAndVectorConfiguration {

        @Bean
        DataSource dataSource() {
            return Mockito.mock(DataSource.class);
        }

        @Bean
        JdbcTemplate jdbcTemplate() {
            return Mockito.mock(JdbcTemplate.class);
        }

        @Bean
        VectorStore vectorStore() {
            return Mockito.mock(VectorStore.class);
        }
    }

}
