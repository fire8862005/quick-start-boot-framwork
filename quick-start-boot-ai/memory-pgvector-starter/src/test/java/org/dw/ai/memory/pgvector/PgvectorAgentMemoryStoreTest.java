package org.dw.ai.memory.pgvector;

import java.util.List;

import org.dw.ai.api.model.AgentMemoryQuery;
import org.junit.jupiter.api.Test;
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

}
