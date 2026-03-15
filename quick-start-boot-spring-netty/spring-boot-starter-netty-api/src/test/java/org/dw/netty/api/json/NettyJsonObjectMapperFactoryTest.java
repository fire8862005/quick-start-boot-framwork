package org.dw.netty.api.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

class NettyJsonObjectMapperFactoryTest {

    @Test
    void shouldAlignWithDefaultJsonRuntimeRules() throws Exception {
        ObjectMapper objectMapper = NettyJsonObjectMapperFactory.createDefaultMapper();

        String json = objectMapper.writeValueAsString(new FactoryPayload(
                9007199254740992L,
                LocalDateTime.of(2026, 3, 15, 10, 0)));

        assertThat(json)
                .contains("\"id\":\"9007199254740992\"")
                .contains("\"createdAt\":\"2026-03-15 10:00:00\"");
    }

    record FactoryPayload(Long id, LocalDateTime createdAt) {
    }
}
