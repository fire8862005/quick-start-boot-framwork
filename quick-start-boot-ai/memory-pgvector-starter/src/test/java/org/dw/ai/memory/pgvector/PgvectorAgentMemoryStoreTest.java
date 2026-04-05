package org.dw.ai.memory.pgvector;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentMemoryQuery;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证长期记忆查询会同时按 ownerId/sessionId 过滤，并对值做基础转义。
 */
class PgvectorAgentMemoryStoreTest {

    @Test
    void shouldBuildSafeOwnerAndSessionFilter() {
        VectorStore vectorStore = mock(VectorStore.class);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        PgvectorAgentMemoryStore store = new PgvectorAgentMemoryStore(vectorStore);

        store.search(new AgentMemoryQuery("o'1", "s'1", "hello", 3));

        org.mockito.ArgumentCaptor<SearchRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(requestCaptor.capture());
        SearchRequest request = requestCaptor.getValue();
        assertThat(request.hasFilterExpression()).isTrue();
        assertThat(String.valueOf(request.getFilterExpression()))
                .contains("ownerId")
                .contains("sessionId")
                .contains("\\'");
    }

    @Test
    void shouldNormalizeCompactUuidBeforeSaving() {
        VectorStore vectorStore = mock(VectorStore.class);
        PgvectorAgentMemoryStore store = new PgvectorAgentMemoryStore(vectorStore);

        store.save(List.of(new AgentMemoryRecord(
                "ac8af5dc21fe49939fd4ad486c8896cc",
                "u1",
                "s1",
                "以后回答尽量简洁",
                "preference",
                5,
                LocalDateTime.of(2026, 4, 5, 10, 0),
                Map.of())));

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<List<Document>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(captor.getValue())
                .singleElement()
                .extracting(Document::getId)
                .isEqualTo("ac8af5dc-21fe-4993-9fd4-ad486c8896cc");
    }

}
