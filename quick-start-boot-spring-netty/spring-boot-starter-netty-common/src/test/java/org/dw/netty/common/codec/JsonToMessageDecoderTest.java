package org.dw.netty.common.codec;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.message.AbstractMessage;
import org.junit.jupiter.api.Test;

import io.netty.handler.codec.DecoderException;
import io.netty.channel.embedded.EmbeddedChannel;

class JsonToMessageDecoderTest {

    @Test
    void shouldFailWhenJsonBodyIsInvalid() {
        ObjectMapper objectMapper = new ObjectMapper();
        EmbeddedChannel channel = new EmbeddedChannel(new JsonToMessageDecoder(objectMapper));

        assertThatThrownBy(() -> channel.writeInbound("{invalid json"))
                .isInstanceOf(DecoderException.class);
    }

    @Test
    void shouldFailWhenMessageTypeIsUnknown() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerSubtypes(TestJsonMessage.class);
        EmbeddedChannel channel = new EmbeddedChannel(new JsonToMessageDecoder(objectMapper));

        assertThatThrownBy(() -> channel.writeInbound("{\"messageType\":\"unknownType\",\"content\":\"hello\"}"))
                .isInstanceOf(DecoderException.class);
    }

    @JsonTypeName("testJson")
    static class TestJsonMessage extends AbstractMessage {
        private String content;

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }
}
