package org.dw.reliablemessage.store.mongodb.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.dw.reliablemessage.store.mongodb.document.ProcessingMessageDocument;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;
import org.springframework.data.mongodb.core.mapping.MongoPersistentProperty;
import org.springframework.data.mapping.context.MappingContext;

/**
 * Mongo 索引初始化测试。
 */
class MongoReliableMessageIndexInitializerTest {

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void shouldEnsureResolvedIndexesForConfiguredDocuments() throws Exception {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MappingContext mappingContext = mock(MappingContext.class);
        MongoPersistentEntityIndexResolver indexResolver = mock(MongoPersistentEntityIndexResolver.class);
        IndexOperations processingIndexOps = mock(IndexOperations.class);
        IndexOperations parkedIndexOps = mock(IndexOperations.class);
        MongoPersistentEntity processingEntity = mock(MongoPersistentEntity.class);
        MongoPersistentEntity parkedEntity = mock(MongoPersistentEntity.class);
        MongoPersistentEntityIndexResolver.IndexDefinitionHolder processingIndex =
                mock(MongoPersistentEntityIndexResolver.IndexDefinitionHolder.class);
        MongoPersistentEntityIndexResolver.IndexDefinitionHolder parkedIndex1 =
                mock(MongoPersistentEntityIndexResolver.IndexDefinitionHolder.class);
        MongoPersistentEntityIndexResolver.IndexDefinitionHolder parkedIndex2 =
                mock(MongoPersistentEntityIndexResolver.IndexDefinitionHolder.class);
        MongoPersistentEntityIndexResolver.IndexDefinitionHolder parkedIndex3 =
                mock(MongoPersistentEntityIndexResolver.IndexDefinitionHolder.class);
        MongoPersistentEntityIndexResolver.IndexDefinitionHolder parkedIndex4 =
                mock(MongoPersistentEntityIndexResolver.IndexDefinitionHolder.class);
        when(mappingContext.getPersistentEntity(ProcessingMessageDocument.class)).thenReturn(processingEntity);
        when(mappingContext.getPersistentEntity(ConsumerParkedDocument.class)).thenReturn(parkedEntity);
        when(indexResolver.resolveIndexForEntity(processingEntity)).thenReturn(List.of(processingIndex));
        when(indexResolver.resolveIndexForEntity(parkedEntity)).thenReturn(List.of(parkedIndex1, parkedIndex2, parkedIndex3, parkedIndex4));
        when(mongoTemplate.indexOps(ProcessingMessageDocument.class)).thenReturn(processingIndexOps);
        when(mongoTemplate.indexOps(ConsumerParkedDocument.class)).thenReturn(parkedIndexOps);
        MongoReliableMessageIndexInitializer initializer = new MongoReliableMessageIndexInitializer(
                mongoTemplate,
                mappingContext,
                indexResolver,
                List.of(ProcessingMessageDocument.class, ConsumerParkedDocument.class)
        );

        initializer.afterPropertiesSet();

        verify(processingIndexOps).ensureIndex(processingIndex);
        verify(parkedIndexOps).ensureIndex(parkedIndex1);
        verify(parkedIndexOps).ensureIndex(parkedIndex2);
        verify(parkedIndexOps).ensureIndex(parkedIndex3);
        verify(parkedIndexOps).ensureIndex(parkedIndex4);
    }

    @Test
    void shouldDeclareMongoIndexMetadataOnDocuments() {
        CompoundIndex processingIndex = ProcessingMessageDocument.class.getAnnotation(CompoundIndex.class);
        CompoundIndexes parkedIndexes = ConsumerParkedDocument.class.getAnnotation(CompoundIndexes.class);

        assertThat(processingIndex).isNotNull();
        assertThat(processingIndex.def()).isEqualTo("{'status': 1, 'createdAt': 1}");
        assertThat(parkedIndexes).isNotNull();
        assertThat(parkedIndexes.value())
                .extracting(CompoundIndex::def)
                .containsExactlyInAnyOrder(
                        "{'status': 1, 'createdAt': -1}",
                        "{'digest': 1, 'status': 1, 'createdAt': -1}",
                        "{'listenerId': 1, 'status': 1, 'createdAt': -1}",
                        "{'groupId': 1, 'status': 1, 'createdAt': -1}"
                );
    }
}
