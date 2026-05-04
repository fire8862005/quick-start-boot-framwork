package org.dw.reliablemessage.store.mongodb.config;

import java.util.List;

import org.dw.reliablemessage.store.mongodb.document.ConsumerParkedDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerMessageDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerRetryDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerBlockDocument;
import org.dw.reliablemessage.store.mongodb.document.ConsumerCommitDocument;
import org.dw.reliablemessage.store.mongodb.document.ProcessingMessageDocument;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;
import org.springframework.data.mongodb.core.mapping.MongoPersistentProperty;
import org.springframework.data.mapping.context.MappingContext;

/**
 * reliable-message Mongo 索引初始化器。
 * <p>
 * 索引定义直接贴在 Mongo document 上，这里只负责把注解元数据解析并落到 Mongo，
 * 避免把 Mongo 特有索引语义泄漏到共享 API model。
 */
public class MongoReliableMessageIndexInitializer implements InitializingBean {

    private final MongoTemplate mongoTemplate;
    private final MappingContext<? extends MongoPersistentEntity<?>, MongoPersistentProperty> mappingContext;
    private final MongoPersistentEntityIndexResolver indexResolver;
    private final List<Class<?>> indexedDocumentTypes;

    public MongoReliableMessageIndexInitializer(MongoTemplate mongoTemplate, MongoConverter mongoConverter) {
        this(mongoTemplate,
                mongoConverter.getMappingContext(),
                new MongoPersistentEntityIndexResolver(mongoConverter.getMappingContext()),
                List.of(ProcessingMessageDocument.class,
                        ConsumerMessageDocument.class,
                        ConsumerParkedDocument.class,
                        ConsumerRetryDocument.class,
                        ConsumerBlockDocument.class,
                        ConsumerCommitDocument.class));
    }

    MongoReliableMessageIndexInitializer(
            MongoTemplate mongoTemplate,
            MappingContext<? extends MongoPersistentEntity<?>, MongoPersistentProperty> mappingContext,
            MongoPersistentEntityIndexResolver indexResolver,
            List<Class<?>> indexedDocumentTypes) {
        this.mongoTemplate = mongoTemplate;
        this.mappingContext = mappingContext;
        this.indexResolver = indexResolver;
        this.indexedDocumentTypes = indexedDocumentTypes;
    }

    @Override
    public void afterPropertiesSet() {
        indexedDocumentTypes.forEach(this::ensureIndexes);
    }

    private void ensureIndexes(Class<?> documentType) {
        MongoPersistentEntity<?> entity = mappingContext.getPersistentEntity(documentType);
        if (entity == null) {
            return;
        }
        var indexOperations = mongoTemplate.indexOps(documentType);
        if (indexOperations == null) {
            return;
        }
        indexResolver.resolveIndexForEntity(entity)
                .forEach(indexOperations::ensureIndex);
    }
}
