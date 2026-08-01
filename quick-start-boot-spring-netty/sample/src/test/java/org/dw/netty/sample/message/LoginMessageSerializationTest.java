package org.dw.netty.sample.message;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.api.json.NettyJsonObjectMapperFactory;
import org.junit.jupiter.api.Test;

class LoginMessageSerializationTest {

    @Test
    void shouldSerializeSingleLogicalMessageType() throws Exception {
        ObjectMapper objectMapper = NettyJsonObjectMapperFactory.createDefaultMapper();
        LoginMessage message = new LoginMessage("dw", "123");

        String json = objectMapper.writeValueAsString(message);

        assertThat(countOccurrences(json, "\"messageType\"")).isEqualTo(1);
        assertThat(json).contains("\"messageType\":\"login\"");
        assertThat(json).doesNotContain("org.dw.netty.sample.message.LoginMessage");
    }

    private int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

}
