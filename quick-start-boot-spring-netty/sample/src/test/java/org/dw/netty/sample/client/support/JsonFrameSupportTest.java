package org.dw.netty.sample.client.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class JsonFrameSupportTest {

    @Test
    void shouldEncodeAndDecodeJsonFrame() throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] payload = "{\"messageType\":\"chat\"}".getBytes(StandardCharsets.UTF_8);

        JsonFrameSupport.writeFrame(outputStream, payload);

        ByteArrayInputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());
        String decoded = JsonFrameSupport.readFrameAsString(inputStream);

        assertThat(decoded).isEqualTo("{\"messageType\":\"chat\"}");
    }

}
