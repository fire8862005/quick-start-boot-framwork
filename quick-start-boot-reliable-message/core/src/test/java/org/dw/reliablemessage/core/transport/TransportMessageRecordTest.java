package org.dw.reliablemessage.core.transport;

import java.util.Map;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TransportMessageRecordTest {

    @Test
    void shouldReadAttributeByAttributeKey() {
        TransportMessageRecord record = new TransportMessageRecord(
                "topic-a",
                0,
                1L,
                "cursor-a",
                "payload-a",
                Map.of(ReliableMessageAttributeKeys.DIGEST.name(), "digest-a")
        );

        assertThat(record.getAttribute(ReliableMessageAttributeKeys.DIGEST)).isEqualTo("digest-a");
    }

    @Test
    void shouldReturnNullWhenAttributeIsMissing() {
        TransportMessageRecord record = new TransportMessageRecord(
                "topic-a",
                0,
                1L,
                "cursor-a",
                "payload-a",
                null
        );

        assertThat(record.getAttribute(ReliableMessageAttributeKeys.DIGEST)).isNull();
    }
}
