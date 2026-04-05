package org.dw.ai.memory.pgvector;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.port.AgentMemoryStore;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

/**
 * 基于 pgvector 的长期记忆实现。
 */
public class PgvectorAgentMemoryStore implements AgentMemoryStore {

    private final VectorStore vectorStore;

    public PgvectorAgentMemoryStore(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public List<AgentMemoryRecord> search(AgentMemoryQuery query) {
        SearchRequest.Builder builder = SearchRequest.builder()
                .query(query.query())
                .topK(query.topK());
        String filterExpression = buildFilterExpression(query);
        if (filterExpression != null) {
            builder.filterExpression(filterExpression);
        }
        return this.vectorStore.similaritySearch(builder.build())
                .stream()
                .map(document -> new AgentMemoryRecord(
                        document.getId(),
                        stringMetadata(document.getMetadata(), "ownerId"),
                        stringMetadata(document.getMetadata(), "sessionId"),
                        document.getText(),
                        stringMetadata(document.getMetadata(), "memoryType"),
                        integerMetadata(document.getMetadata(), "importance"),
                        parseCreatedAt(stringMetadata(document.getMetadata(), "createdAt")),
                        document.getMetadata()))
                .toList();
    }

    @Override
    public void save(List<AgentMemoryRecord> records) {
        List<Document> documents = records.stream()
                .map(record -> new Document(normalizeDocumentId(record.id()), record.content(), metadata(record)))
                .toList();
        this.vectorStore.add(documents);
    }

    private Map<String, Object> metadata(AgentMemoryRecord record) {
        Map<String, Object> metadata = new HashMap<>();
        if (record.metadata() != null) {
            metadata.putAll(record.metadata());
        }
        metadata.put("ownerId", record.ownerId());
        metadata.put("sessionId", record.sessionId());
        metadata.put("memoryType", record.memoryType());
        metadata.put("importance", record.importance());
        metadata.put("createdAt", normalizeCreatedAt(record.createdAt()).toString());
        return metadata;
    }

    private String stringMetadata(Map<String, Object> metadata, String key) {
        Object value = metadata == null ? null : metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private int integerMetadata(Map<String, Object> metadata, String key) {
        Object value = metadata == null ? null : metadata.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return value == null ? 0 : Integer.parseInt(String.valueOf(value));
    }

    private String buildFilterExpression(AgentMemoryQuery query) {
        String ownerId = safeFilterValue(query.ownerId());
        String sessionId = safeFilterValue(query.sessionId());
        if (ownerId == null && sessionId == null) {
            return null;
        }
        if (ownerId != null && sessionId != null) {
            return "ownerId == '" + ownerId + "' && sessionId == '" + sessionId + "'";
        }
        if (ownerId != null) {
            return "ownerId == '" + ownerId + "'";
        }
        return "sessionId == '" + sessionId + "'";
    }

    private String safeFilterValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.replace("\\", "\\\\").replace("'", "\\'");
    }

    private LocalDateTime parseCreatedAt(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(value);
        }
        catch (Exception ex) {
            return LocalDateTime.now();
        }
    }

    private LocalDateTime normalizeCreatedAt(LocalDateTime createdAt) {
        return createdAt == null ? LocalDateTime.now() : createdAt;
    }

    private String normalizeDocumentId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        try {
            return UUID.fromString(rawId).toString();
        }
        catch (IllegalArgumentException ignore) {
            // 继续尝试把 32 位无横线 UUID 规范化。
        }
        if (rawId.matches("^[0-9a-fA-F]{32}$")) {
            String normalized = rawId.replaceFirst(
                    "([0-9a-fA-F]{8})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{12})",
                    "$1-$2-$3-$4-$5");
            return UUID.fromString(normalized).toString();
        }
        return UUID.randomUUID().toString();
    }

}
