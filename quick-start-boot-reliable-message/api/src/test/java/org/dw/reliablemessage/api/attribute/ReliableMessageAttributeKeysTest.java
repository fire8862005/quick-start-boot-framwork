package org.dw.reliablemessage.api.attribute;

import org.junit.jupiter.api.Test;
import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;

class ReliableMessageAttributeKeysTest {

    @Test
    void shouldExposeFrameworkTransportAttributeKeys() {
        assertThat(ReliableMessageAttributeKeys.TYPE.name()).isEqualTo("x-reliable-message-type");
        assertThat(ReliableMessageAttributeKeys.SUBTYPE.name()).isEqualTo("x-reliable-message-subtype");
        assertThat(ReliableMessageAttributeKeys.DIGEST.name()).isEqualTo("x-reliable-message-digest");
        assertThat(ReliableMessageAttributeKeys.MESSAGE_ID.name()).isEqualTo("x-reliable-message-message-id");
        assertThat(ReliableMessageAttributeKeys.MESSAGE_KEY.name()).isEqualTo("x-reliable-message-message-key");
        assertThat(ReliableMessageAttributeKeys.ROCKETMQ_MESSAGE_ID.name()).isEqualTo("x-rocketmq-message-id");
    }

    @Test
    void shouldReuseCoreAttributeKeyRegistry() {
        AttributeKey<String> digest = AttributeKey.valueOf("x-reliable-message-digest", String.class);

        assertThat(ReliableMessageAttributeKeys.DIGEST).isSameAs(digest);
    }
}
