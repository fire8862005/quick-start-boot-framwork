package org.dw.netty.sample.client.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class JsonV1FrameSupportTest {

    @Test
    void shouldEncodeAndDecodeJsonV1Frame() throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] payload = "{\"messageType\":\"chat\"}".getBytes(StandardCharsets.UTF_8);

        JsonV1FrameSupport.writeFrame(outputStream, payload);

        ByteArrayInputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());
        String decoded = JsonV1FrameSupport.readFrameAsString(inputStream);

        assertThat(decoded).isEqualTo("{\"messageType\":\"chat\"}");
    }
}
