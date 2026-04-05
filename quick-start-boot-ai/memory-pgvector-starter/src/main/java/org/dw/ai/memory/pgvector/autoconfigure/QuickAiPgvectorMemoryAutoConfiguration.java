package org.dw.ai.memory.pgvector.autoconfigure;

import javax.sql.DataSource;

import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.dw.ai.memory.pgvector.AgentJdbcSchemaInitializer;
import org.dw.ai.memory.pgvector.JdbcCheckpointStore;
import org.dw.ai.memory.pgvector.JdbcRunStore;
import org.dw.ai.memory.pgvector.PgvectorAgentMemoryStore;
import org.dw.ai.memory.pgvector.QuickAiJdbcProperties;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * PostgreSQL + pgvector 存储自动装配。
 */
@AutoConfiguration(afterName = {
        "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
        "org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration"
})
@EnableConfigurationProperties(QuickAiJdbcProperties.class)
@ConditionalOnBean({DataSource.class, VectorStore.class})
public class QuickAiPgvectorMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AgentJdbcSchemaInitializer agentJdbcSchemaInitializer(DataSource dataSource, QuickAiJdbcProperties properties) {
        AgentJdbcSchemaInitializer initializer = new AgentJdbcSchemaInitializer(dataSource, properties);
        initializer.initialize();
        return initializer;
    }

    @Bean
    @ConditionalOnMissingBean(CheckpointStore.class)
    public CheckpointStore checkpointStore(JdbcTemplate jdbcTemplate) {
        return new JdbcCheckpointStore(jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(RunStore.class)
    public RunStore runStore(JdbcTemplate jdbcTemplate) {
        return new JdbcRunStore(jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(AgentMemoryStore.class)
    public AgentMemoryStore agentMemoryStore(VectorStore vectorStore) {
        return new PgvectorAgentMemoryStore(vectorStore);
    }

}
